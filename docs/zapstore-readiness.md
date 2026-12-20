# Circadiano release decision

**Signed locally. Publication pending.** [Candidate evidence](release-0.2.2.md) · [Hardware verification](android-review.md) · [Privacy statement](privacy-policy.md).

## Identity and continuity

| Item | Status |
| --- | --- |
| Public package | `com.circadiano.app` · Android 8+ · version `0.2.2-public` · code 22 |
| Android certificate SHA-256 | `00884ce804d496de5c2edf9b0aa24c3a81240fdb53c5ba109ee55386f17237dc` |
| Legacy install | Debug-signed `com.circadiano.app.public`, code 20. The verified historical certificate ends in `1e7465069`. The new package keeps it intact and starts with its own local storage. |
| Signing recovery | Dedicated encrypted keystore outside Git. Owner confirmation of an independent offline recovery copy and separately stored password is pending. |
| Zapstore | Intended existing publisher identified by public proof on the owner's previous app. No secret is kept in the project. First claim and signer approval outstanding. |
| Read-only catalog check | zsp 2.2.0 reported no listing, published code 0, no ownership proof, no authorized signer. Check again immediately before publication. |

## Publication checklist

- [x] Pin the Android certificate, check the signed release, reject a false pin and a repeated version, verify the installed APK and keep the old installation intact. A same-version reinstall exercises replacement. The first release has no earlier production version to upgrade from.
- [x] Review the dependency inventory, SBOM, [third-party notices](../THIRD_PARTY_NOTICES.md), [asset history](../ASSET_PROVENANCE.md) and [protocol decisions](../governance/claim-ledger.md). The new sunrise uses original generated artwork. Historical artwork is excluded. The code remains MIT licensed.
- [x] Include real TCL screenshots, general-wellness copy, public project contact and provider disclosures. Keep the optional protocol off by default. Review the [privacy statement](privacy-policy.md) when providers or retention change.
- [ ] Confirm republication rights for the five remaining owner-supplied Kruse entries and independent signing recovery with the owner. Never request the password or signer connection string in chat.
- [ ] Review the remaining [device limits](android-review.md) and expected launch traffic. Free access is subject to [Open-Meteo terms](https://open-meteo.com/en/terms) and [MET Norway traffic requirements](https://api.met.no/doc/TermsOfService). The three-hour weather and six-hour air quality caches reduce load. Recheck aggregate usage as distribution grows. Keep service credentials out of the APK.
- [ ] Complete the interactive ownership proof, verify the signer against the intended public key, and record proof expiry. Publish only the previously verified file on GitHub and Zapstore.
- [ ] Retrieve each public download independently, compare the SHA-256 with the signed candidate and check the package and signer. Test installation from each download and confirm the relay listing and channel. Record the two public URLs and proof renewal date.

## Release procedure

Use JDK 17, SDK 36 and Build Tools 36.0.0. Run in a clean checkout. Use the existing owner-controlled keystore outside the repository. Never put passwords, Nostr secrets or keystore contents in source or logs.

Set KEYSTORE to the existing keystore path and KEY_ALIAS to its alias. The script prompts locally for passwords, builds, verifies the signed candidate and places it at the path specified by the listing. It refuses to overwrite an existing signed APK.

```sh
scripts/prepare-zapstore
zsp check --json zapstore.yaml
```

Set LAST_CODE from the highest published code for this package, using 0 only for a verified first release. Obtain TRUSTED_CERT_SHA256 independently from the approved key. The offline check verifies the package, debug flag, version increase, ARM64 presence, signature, pinned certificate and ZIP alignment. It cannot verify the catalog or prove runtime compatibility.

Follow [Zapstore publishing help](https://zapstore.dev/help/publish) with zsp 2 or newer. The [zapstore.yaml](../zapstore.yaml) selects the local signed file so the historical APKs cannot be auto-selected. The listing declares MIT for the code.

* Run `zsp check` with that file present. Confirm admission, current listing, channel, claim and version. Supply one complete APK supporting arm64-v8a with an increased version code. The default channel is main.
* When ready to publish, run the interactive `zsp` wizard to prove ownership with the APK signing key and bind the publisher pubkey. Review the generated YAML and publication choices before submitting. The wizard can publish. Keep the signing identity private.
* For subsequent releases with a valid claim, use `zsp publish` with the approved signer. For catalog-managed updates switch to a public release source with an unambiguous production asset. Never expose a private repository just to enable automation.
* After relay verification, check the listing, hash, signer, install, upgrade, widgets and alarm persistence. Record the certificate fingerprint, version, SHA-256, Git commit and claim renewal date.
