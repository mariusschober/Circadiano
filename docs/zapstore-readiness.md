# Circadiano release decision

**Hold publication.** The public build targets Android 8 and newer. It uses package `com.circadiano.app.public`, code 22, version `0.2.2-public`. See the [0.2.2 verification record](release-0.2.2.md) for test results. An unsigned build is an input to signing only.

## Evidence and risk

* `aapt dump badging` and `apksigner verify --print-certs` identified the tracked MVP as debuggable, version code 20, Android Debug SHA-256 `3af50cab6e0515f478413e79786958671913b2cae67037defe537bb1e7465069`. The benchmark APK has that same signer and code 1. The aligned APK fails signature verification. Keep all three out of distribution.
* Compare the installed package and signer with the intended production identity before migration. Android normally requires continuity of signing keys for an update. A different production key cannot silently replace a debug install. Uninstalling deletes local data. Preserve any valuable data first, or choose a separate production ID and update the listing, scripts and migration plan. See [Android app signing](https://developer.android.com/studio/publish/app-signing).
* Confirm who controls the production keystore and recovery backup. Choose the lasting Zapstore publishing pubkey separately. A read-only check with zsp 2.2.0 against the historical debug APK reported no listing, published code 0 and no proof for that certificate. Check again with the production signature. The installed TCL certificate is unknown.

## Product gates before public distribution

1. The code licence is MIT. Confirm distribution rights for the sunrise and opt-in protocol. See [asset provenance](../ASSET_PROVENANCE.md). Review protocol copy and approval records for public use. Keep the listing within general wellness.
2. Finish the [privacy statement](privacy-policy.md) with publisher, contact and jurisdiction. Host it and provide a public link. Check that the signed build matches the statement, including place queries, rounded provider requests, retention, backup exclusions and deletion.
3. The planned free, ad-free, non-commercial app appears eligible for free access. Confirm expected traffic against [Open-Meteo terms](https://open-meteo.com/en/terms). Free service is limited to noncommercial use and fewer than 10,000 calls/day, 5,000/hour and 600/minute. Limits can apply by IP and application. Avoid assuming a daily quota per installation. A commercial deployment needs suitable provider access. Review [MET Norway traffic requirements](https://api.met.no/doc/TermsOfService), including the aggregate 20 requests per second limit, direct IP logging, contactability and caching. Keep any paid credentials out of the APK. Review [CAMS attribution](https://open-meteo.com/en/docs/air-quality-api), marine and geocoder credits, links and CC BY 4.0 obligations on every surface including widgets.
4. Run the [hardware checks](android-review.md) and review third-party notices, dependency inventory and SBOM at the final commit. Prepare current screenshots and release notes. The QA package uses debug signing and a separate sandbox.
5. Confirm the public package ID, code and signer with a clean install and a same-signer upgrade on a dedicated device. Verify existing user migration independently.

## Release procedure

Use JDK 17, SDK 36 and Build Tools 36.0.0. Run in a clean checkout. Use the existing owner-controlled keystore outside the repository. Never put passwords, Nostr secrets or keystore contents in source or logs.

Set KEYSTORE to the existing keystore path and KEY_ALIAS to its alias. The script prompts locally for passwords, builds, verifies the signed candidate and places it at the path specified by the listing. It refuses to overwrite an existing signed APK.

```sh
scripts/prepare-zapstore
zsp check --json zapstore.yaml
```

Set LAST_CODE from the highest published code for this package, using 0 only for a verified first release. Obtain TRUSTED_CERT_SHA256 independently from the approved key. The offline check verifies the package, debug flag, version increase, ARM64 presence, signature, pinned certificate and ZIP alignment. It cannot verify the catalog or prove runtime compatibility.

Follow [Zapstore publishing help](https://zapstore.dev/help/publish) with zsp 2 or newer. The draft [zapstore.yaml](../zapstore.yaml) selects the local signed file so the historical APKs cannot be auto-selected. The listing declares MIT for the code. Add verified screenshots and a public website when available.

* Run `zsp check` with that file present. Confirm admission, current listing, channel, claim and version. Supply one complete APK supporting arm64-v8a with an increased version code. The default channel is main.
* When ready to publish, run the interactive `zsp` wizard to prove ownership with the APK signing key and bind the publisher pubkey. Review the generated YAML and publication choices before submitting. The wizard can publish. Keep the signing identity private.
* For subsequent releases with a valid claim, use `zsp publish` with the approved signer. For catalog-managed updates switch to a public release source with an unambiguous production asset. Never expose a private repository just to enable automation.
* After relay verification, check the listing, hash, signer, install, upgrade, widgets and alarm persistence. Record the certificate fingerprint, version, SHA-256, Git commit and claim renewal date.
