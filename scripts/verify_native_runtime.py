"""Check ncar's JNI dependency closure, shared STL symbols and declared page-size support."""
import argparse
from dataclasses import dataclass, field
import hashlib
import json
from pathlib import Path
import struct
import zipfile
from release_metadata import load_properties

VENDOR = {'libjdds_arm64-v8a.so', 'libddsc.so', 'libddscxx.so',
          'libddstool_arm64-v8a.so', 'libtogg_utils_arm64-v8a.so'}
SYSTEM = {'libc.so', 'libm.so', 'libdl.so', 'liblog.so', 'libz.so'}


@dataclass
class Elf:
    name: str
    alignment: list
    needed: list = field(default_factory=list)
    imports: set = field(default_factory=set)
    exports: set = field(default_factory=set)
    sha256: str = ''
    load_ranges: list = field(default_factory=list)
    relro_16kb_safe: bool = True


def read_elf(name, data):
    if data[:6] != b'\x7fELF\x02\x01' or struct.unpack_from('<H', data, 18)[0] != 183:
        raise ValueError(f'{name}: expected arm64 ELF')
    offset = struct.unpack_from('<Q', data, 32)[0]
    step, count = struct.unpack_from('<HH', data, 54)
    headers = [struct.unpack_from('<IIQQQQQQ', data, offset + i * step) for i in range(count)]
    result = Elf(name, [h[-1] for h in headers if h[0] == 1], sha256=hashlib.sha256(data).hexdigest())
    if not result.alignment:
        raise ValueError(f'{name}: no load segments')
    result.load_ranges = [(h[2], h[3]) for h in headers if h[0] == 1]
    for relro in (h for h in headers if h[0] == 0x6474e552):
        end = relro[3] + relro[6]
        containing = [h for h in headers if h[0] == 1 and h[3] <= relro[3] < h[3] + h[6]]
        if end % 16384 and any(h[3] + h[6] > end for h in containing):
            result.relro_16kb_safe = False
    dynamic = next((h for h in headers if h[0] == 2), None)
    if dynamic:
        tags = [struct.unpack_from('<qQ', data, i) for i in range(dynamic[2], dynamic[2] + dynamic[5], 16)]
        strings = next(value for tag, value in tags if tag == 5)
        segment = next(h for h in headers if h[0] == 1 and h[3] <= strings < h[3] + h[5])
        base = segment[2] + strings - segment[3]
        result.needed = [data[base + value:data.index(b'\0', base + value)].decode()
                         for tag, value in tags if tag == 1]
    offset = struct.unpack_from('<Q', data, 40)[0]
    step, count = struct.unpack_from('<HH', data, 58)
    sections = [struct.unpack_from('<IIQQQQIIQQ', data, offset + i * step) for i in range(count)]
    for section in sections:
        if section[1] != 11:  # SHT_DYNSYM
            continue
        strings = sections[section[6]]
        table = data[strings[4]:strings[4] + strings[5]]
        for i in range(section[4], section[4] + section[5], section[9]):
            name_offset, info, other, index, value, size = struct.unpack_from('<IBBHQQ', data, i)
            if not name_offset or info >> 4 == 0:
                continue
            symbol = table[name_offset:table.index(b'\0', name_offset)].decode()
            (result.imports if index == 0 else result.exports).add(symbol)
    return result


def verify(libraries, page_size):
    for name in VENDOR | {'libc++_shared.so'}:
        if name not in libraries:
            raise ValueError(f'Missing native dependency: {name}')
    exports = set().union(*(library.exports for library in libraries.values()))
    for name in VENDOR | {'libc++_shared.so'}:
        library = libraries[name]
        if min(library.alignment) < page_size:
            raise ValueError(f'{name}: ELF alignment {min(library.alignment)} is below {page_size}')
        if any((address - offset) % page_size for offset, address in library.load_ranges):
            raise ValueError(f'{name}: load offsets do not match page-size alignment')
        if page_size == 16384 and not library.relro_16kb_safe:
            raise ValueError(f'{name}: RELRO shares a partial 16 KB page with writable data')
        missing = set(library.needed) - SYSTEM - libraries.keys()
        if missing:
            raise ValueError(f'{name}: missing dependencies {sorted(missing)}')
        # Verify the selected shared STL can supply the vendor's C++ ABI, not just its filename.
        missing_symbols = {symbol for symbol in library.imports if symbol.startswith('_Z')} - exports
        if missing_symbols:
            raise ValueError(f'{name}: missing C++ symbols {sorted(missing_symbols)[:8]}')
    return {'declared_page_size': page_size,
            'compatible_16kb': all(min(library.alignment) >= 16384 and library.relro_16kb_safe and
                                   all((address - offset) % 16384 == 0 for offset, address in library.load_ranges)
                                   for name, library in libraries.items() if name in VENDOR | {'libc++_shared.so'}),
            'cpp_runtime_sha256': libraries['libc++_shared.so'].sha256,
            'vendor_libraries': sorted(VENDOR)}


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--archive', type=Path, help='APK or AAR to inspect')
    parser.add_argument('--runtime', type=Path, help='Official NDK shared STL for source-library validation')
    parser.add_argument('--page-size', type=int, choices=[4096, 16384],
                        default=int(load_properties(Path(__file__).resolve().parents[1] / 'version.properties')['NATIVE_PAGE_SIZE']))
    parser.add_argument('--forbid-rive', action='store_true')
    args = parser.parse_args()
    try:
        if args.archive:
            with zipfile.ZipFile(args.archive) as archive:
                files = {Path(name).name: archive.read(name) for name in archive.namelist()
                         if '/arm64-v8a/' in name and name.endswith('.so')}
            if args.forbid_rive and 'librive-android.so' in files:
                raise ValueError('Smoke APK must not contain Rive')
        else:
            directory = Path(__file__).resolve().parents[1] / 'foundation-car-dds/src/main/jniLibs/arm64-v8a'
            files = {file.name: file.read_bytes() for file in directory.glob('*.so')}
            if args.runtime:
                files['libc++_shared.so'] = args.runtime.read_bytes()
        libraries = {name: read_elf(name, data) for name, data in files.items()}
        print(json.dumps(verify(libraries, args.page_size), indent=2))
    except (ValueError, OSError, KeyError, struct.error, StopIteration) as error:
        parser.exit(1, f'Native validation failed: {error}\n')
