# ncar release process

The checked-in first package candidate is **0.1.0** and pins Foundation **0.1.66**.
These are candidates, not proof that either version is already published.

The SDK workflow validates PR/main changes without a signed demo. Validation checks out
Foundation main as a local composite and builds the unit tests, all four release AARs,
and the Rive-free native smoke APKs. Repository or organization secrets `PACKAGES_KEY`
and `PACKAGES_USERNAME` must grant access to the private Foundation repository/packages.
A fork PR cannot run these private-dependency checks. This preparation did not configure
remote secrets; confirm their availability before relying on the first GitHub run.

Publication is a manual main-only action with `publish=true`:

1. Release Foundation first, including `nui-scene`, and confirm its package version exists.
2. Review `version.properties`: ncar version, exact `NFOUNDATION_VERSION`, native page size.
3. Merge reviewed ncar sources into main, then explicitly dispatch publication.
4. The job validates the version/tag and builds against the **published** Foundation
   dependency, not a local placeholder. Native checks use the declared page-size support.
5. Publish `foundation-car`, `foundation-car-scene`, `foundation-car-dds` and
   `foundation-car-runtime` together;
   tag the source only after successful publication. The main merge alone does not publish.

Publishing tasks reject an omitted/local Foundation version. For local POM inspection,
which does not upload anything:

```sh
./gradlew -PnfoundationVersion=<released-foundation-version> \
  :foundation-car:generatePomFileForReleasePublication \
  :foundation-car-scene:generatePomFileForReleasePublication \
  :foundation-car-runtime:generatePomFileForReleasePublication \
  :foundation-car-dds:generatePomFileForReleasePublication
```

The scene POM must contain the exact Foundation version and the DDS POM must contain the
same-version core and runtime modules; the core POM has no native runtime.
`version.properties` is not automatically modified by CI.
Each release requires an explicit bump. If publication is interrupted, inspect existing
immutable package versions before retrying; no automatic overwrite/rollback is attempted.

See [NATIVE_RUNTIME.md](NATIVE_RUNTIME.md): the current vendor package supports arm64/4 KB,
and a rebuilt vendor package is still required for 16 KB devices. A package release does
not certify vehicle permissions, DDS networking/data freshness, or physical ambient commands.
