import unittest
from verify_native_runtime import Elf, VENDOR, verify


def bundle():
    libraries = {name: Elf(name, [4096], ['libc++_shared.so'], {'_ZvendorNeedsCpp'}) for name in VENDOR}
    libraries['libc++_shared.so'] = Elf('libc++_shared.so', [16384], exports={'_ZvendorNeedsCpp'})
    return libraries


class NativeChecks(unittest.TestCase):
    def test_missing_shared_runtime_is_rejected(self):
        libraries = bundle()
        del libraries['libc++_shared.so']
        with self.assertRaisesRegex(ValueError, 'libc\\+\\+_shared'):
            verify(libraries, 4096)

    def test_wrong_runtime_abi_is_rejected(self):
        libraries = bundle()
        libraries['libc++_shared.so'].exports.clear()
        with self.assertRaisesRegex(ValueError, 'C\\+\\+ symbols'):
            verify(libraries, 4096)

    def test_4kb_package_cannot_claim_16kb(self):
        self.assertFalse(verify(bundle(), 4096)['compatible_16kb'])
        with self.assertRaisesRegex(ValueError, 'below 16384'):
            verify(bundle(), 16384)

    def test_patching_alignment_header_cannot_fake_16kb_support(self):
        libraries = bundle()
        for library in libraries.values():
            library.alignment = [16384]
        libraries['libjdds_arm64-v8a.so'].load_ranges = [(4096, 8192)]
        with self.assertRaisesRegex(ValueError, 'load offsets'):
            verify(libraries, 16384)

    def test_unsafe_relro_is_rejected(self):
        libraries = bundle()
        for library in libraries.values():
            library.alignment = [16384]
        libraries['libjdds_arm64-v8a.so'].relro_16kb_safe = False
        with self.assertRaisesRegex(ValueError, 'RELRO'):
            verify(libraries, 16384)

    def test_missing_vendor_dependency_is_rejected(self):
        libraries = bundle()
        libraries['libjdds_arm64-v8a.so'].needed.append('libMissing.so')
        with self.assertRaisesRegex(ValueError, 'libMissing'):
            verify(libraries, 4096)


if __name__ == '__main__':
    unittest.main()
