"""Read the checked-in SDK release version and prevent reusing an existing tag."""
import os
from pathlib import Path
import re
import subprocess


def load_properties(path):
    return dict(line.split("=", 1) for line in Path(path).read_text().splitlines()
                if line and not line.startswith("#"))


def release_metadata(properties):
    parts = [properties[key] for key in ("VERSION_MAJOR", "VERSION_MINOR", "VERSION_PATCH")]
    if not all(re.fullmatch(r"0|[1-9]\d*", part) for part in parts):
        raise ValueError("Release version must contain three nonnegative integers")
    result = {"version": ".".join(parts)}
    if "NFOUNDATION_VERSION" in properties:
        version = properties["NFOUNDATION_VERSION"]
        if not re.fullmatch(r"\d+\.\d+\.\d+", version):
            raise ValueError("A published Foundation version is required")
        result["foundation_version"] = version
        page_size = properties.get("NATIVE_PAGE_SIZE", "")
        if page_size not in ("4096", "16384"):
            raise ValueError("Native page-size support must be declared")
        result["native_page_size"] = page_size
    return result


if __name__ == "__main__":
    values = release_metadata(load_properties("version.properties"))
    tag = "v" + values["version"]
    status = subprocess.run(["git", "show-ref", "--verify", "--quiet", "refs/tags/" + tag]).returncode
    if status != 1:
        raise SystemExit("Release tag already exists or Git tag validation failed: " + tag)
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        for key, value in values.items():
            output.write(f"{key}={value}\n")
            print(f"{key}={value}")
