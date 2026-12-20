# Circadiano release decision

**Hold publication.** The public build targets Android 8 and newer. It uses package `com.circadiano.app.public`, code 21, version `0.2.1-public`. No release tag was advertised at review time. An unsigned build is an input to signing only.

## Evidence and risk

* `aapt dump badging` and `apksigner verify --print-certs` identified the tracked MVP as debuggable, version code 20, Android Debug SHA-256 `3af50cab6e0515f478413e79786958671913b2cae67037defe537bb1e7465069`. The benchmark APK has that same signer and code 1. The aligned APK fails signature verification. Keep all three out of distribution.
* Compare the installed package and signer with the intended production identity before migration. Android normally requires continuity of signing keys for an update. A different production key cannot silently replace a debug install. Uninstalling deletes local data. Preserve any valuable data first, or choose a separate production ID and update the listing, scripts and migration plan. See [Android app signing](https://developer.android.com/studio/publish/app-signing).
* Confirm who controls the production keystore and recovery backup. Choose the lasting Zapstore publishing pubkey separately. No production key, claim, catalog status or installed TCL certificate was verified here.

## Product gates before public distribution

1. Confirm the application licence and distribution rights for the sunrise and opt-in protocol. See [asset provenance](../ASSET_PROVENANCE.md). Review protocol copy and approval records for public use. Keep the listing within general wellness.
2. Finish the [privacy statement](privacy-policy.md) with publisher, contact and jurisdiction. Host it and provide a public link. Check that the signed build matches the statement, including place queries, rounded provider requests, retention, backup exclusions and deletion.
3. Confirm intended commercial use and expected traffic against [Open-Meteo terms](https://open-meteo.com/en/terms). Free service is limited to noncommercial use and fewer than 10,000 calls/day, 5,000/hour and 600/minute. A commercial deployment needs suitable provider access. Keep any paid credentials out of the APK. Review [CAMS attribution](https://open-meteo.com/en/docs/air-quality-api), marine and geocoder credits, links and CC BY 4.0 obligations on every surface including widgets.
4. Run the [hardware checks](android-review.md) and review third-party notices, dependency inventory and SBOM at the final commit. Prepare current screenshots and release notes. The QA package uses debug signing and a separate sandbox.
5. Confirm the public package ID, code and signer with a clean install and a same-signer upgrade on a dedicated device. Verify existing user migration independently.

## Release procedure

Use JDK 17, SDK 36 and Build Tools 36.0.0. Run in a clean checkout. Use the existing owner-controlled keystore outside the repository. Never put passwords, Nostr secrets or keystore contents in source or logs.

```sh
./gradlew :core:test :app:testPublicDebugUnitTest :app:lintPublicRelease :app:assemblePublicRelease
dir=app/build/outputs/apk/public/release
bt="$ANDROID_HOME/build-tools/36.0.0"
"$bt/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --out "$dir/Circadiano.apk" "$dir/app-public-release-unsigned.apk"
scripts/check-zapstore-apk "$dir/Circadiano.apk" "$LAST_CODE" "$TRUSTED_CERT_SHA256"
```

Set LAST_CODE from the highest published code for this package, using 0 only for a verified first release. Obtain TRUSTED_CERT_SHA256 independently from the approved key. The offline check verifies the package, debug flag, version increase, ARM64 presence, signature, pinned certificate and ZIP alignment. It cannot verify the catalog or prove runtime compatibility.

Follow [Zapstore publishing help](https://zapstore.dev/help/publish) with zsp 2 or newer. The draft [zapstore.yaml](../zapstore.yaml) selects the local signed file so the historical APKs cannot be auto-selected. Add verified screenshots, licence and website when available.

* Run `zsp check` with that file present. Confirm admission, current listing, channel, claim and version. Supply one complete APK supporting arm64-v8a with an increased version code. The default channel is main.
* When ready to publish, run the interactive `zsp` wizard to prove ownership with the APK signing key and bind the publisher pubkey. Review the generated YAML and publication choices before submitting. The wizard can publish. Keep the signing identity private.
* For subsequent releases with a valid claim, use `zsp publish` with the approved signer. For catalog-managed updates switch to a public release source with an unambiguous production asset. Never expose a private repository just to enable automation.
* After relay verification, check the listing, hash, signer, install, upgrade, widgets and alarm persistence. Record the certificate fingerprint, version, SHA-256, Git commit and claim renewal date.
