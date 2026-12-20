# Circadiano on Zapstore

**Published 20 December 2026** · [Zapstore](https://zapstore.dev/apps/com.circadiano.app) · [GitHub release](https://github.com/mariusschober/Circadiano/releases/tag/v0.2.2) · [Device tests](android-review.md) · [Privacy](privacy-policy.md)

## 0.2.2 publication record

| Item | Verified value |
| --- | --- |
| App | `com.circadiano.app` · Android 8+ · `0.2.2-public` · code 22 |
| Android source | [546de14](https://github.com/mariusschober/Circadiano/commit/546de1412ab6e69facd910ef6e0599800dc4a94a) · tag `v0.2.2` |
| APK SHA-256 | `18d72aef468a0645da29068b5768949ff3bef0bae131b7c8866ef4844b3e0f33` |
| Certificate SHA-256 | `00884ce804d496de5c2edf9b0aa24c3a81240fdb53c5ba109ee55386f17237dc` |
| Publisher | `npub1uyg6gptcmy007py6x5q8pst4xmxygl8lnmyvf2l7ghvpp7jyz4vq8yxrt5` |
| Ownership proof expires | 19 December 2028 at 14:59:24 UTC. Renew before this date. |
| Relay and channel | `wss://relay.zapstore.dev` · `main` |
| Release event (30063) | `76dcd547599608310470bc44276d2d68ef68ffc09073a75ab1f31ea9ce5823b7` |
| APK event (3063) | `551e5ce69507615b81df884b8927a6762ae22b6ab04aefb77a51e9aa3a18e276` · [Zapstore download](https://cdn.zapstore.dev/18d72aef468a0645da29068b5768949ff3bef0bae131b7c8866ef4844b3e0f33.apk) |

## Verification

- [x] Verified the non-debuggable, signed APK, Android certificate, alignment, ARM64 support and version. Earlier tests rejected an incorrect pin and a repeated version code.
- [x] Reviewed the dependency inventory, SBOM, [third-party notices](../THIRD_PARTY_NOTICES.md), [asset history](../ASSET_PROVENANCE.md) and [protocol decisions](../governance/claim-ledger.md). The owner confirmed distribution rights for the five optional Kruse entries. The old sunrise is excluded from the APK.
- [x] Verified the public publisher against the intended remote signer. The relay returned the ownership proof and linked listing, release and APK events. All six hosted screenshots matched their local subjects and order after WebP compression.
- [x] Downloaded the public APK from GitHub and Zapstore separately. Both matched the signed file, passed certificate checks and installed via ADB on the TCL. Both installed APKs matched on readback. The original debug app and isolated QA installation remain separate. This was an in-place replacement at the same version code.
- [x] Reviewed [device limitations](android-review.md) and provider obligations. Monitor aggregate traffic as distribution grows under [Open-Meteo terms](https://open-meteo.com/en/terms) and [MET Norway traffic requirements](https://api.met.no/doc/TermsOfService). No launch traffic estimate or overnight power result is available.

The owner is handling the independent offline signing backup separately. Its completion has not been verified. Store the recovery password separately from the encrypted keystore.

## Future releases

Publishing is manual. Use JDK 17, SDK 36 and Build Tools 36.0.0. Keep credentials and signer pairing information outside source control and logs. Preserve the existing Android key and Nostr identity.

Set LAST_CODE from the highest published code for this package, using 0 only for a verified first release. Obtain TRUSTED_CERT_SHA256 independently from the approved key. The offline check verifies the package, debug flag, version increase, ARM64 presence, signature, pinned certificate and ZIP alignment. It cannot verify the catalog or prove runtime compatibility.

Set KEYSTORE to the existing keystore path and KEY_ALIAS to its alias. The script prompts locally for passwords, builds, verifies the signed candidate and places it at the path specified by the listing. It refuses to overwrite an existing signed APK.

```sh
scripts/prepare-zapstore
zsp check --json zapstore.yaml
```

Follow [Zapstore publishing help](https://zapstore.dev/help/publish) with zsp 2 or newer. The [zapstore.yaml](../zapstore.yaml) selects the local signed file so the historical APKs cannot be auto-selected. The listing declares MIT for the code.

* Run `zsp check` with that file present. Confirm admission, current listing, channel, claim and version. Supply one complete APK supporting arm64-v8a with an increased version code. The default channel is main.
* For first-time ownership or proof renewal, follow the interactive `zsp` wizard. Verify the publisher pubkey and certificate, then review the preview before submitting. The wizard can publish.
* For subsequent releases with a valid claim, use `zsp publish` with the approved signer. For catalog-managed updates switch to a public release source with an unambiguous production asset. Never expose a private repository just to enable automation.
* After relay verification, check the listing, hash, signer, install, upgrade, widgets and alarm persistence. Record the certificate fingerprint, version, SHA-256, Git commit and claim renewal date.
