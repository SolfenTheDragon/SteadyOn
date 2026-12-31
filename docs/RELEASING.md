# Releasing the Android and Wear OS apps

A tag such as `v0.1.0` starts the Release workflow. It tests, builds and signs both apps, checks them, and prepares a **draft** release
on GitHub. Nothing is public until you publish the draft. The Apple apps aren't part of this.

**Status (2026-12-31):** the tests in the workflow passed on GitHub for `v0.1.0`, which was stopped before signing because it had no licenses page.
Signing and the draft were only run on Windows with a throwaway key, **not yet on GitHub**.

## Set up, once

**Done for this repository on 2026-12-31.** The steps are here for a copy of it, or if the settings are ever lost.

1. Create the key and back it up: step 1 of [ANDROID_INSTALL.md](ANDROID_INSTALL.md). Apps signed with it can only ever be updated with
   the same key.
2. On GitHub, open Settings > Environments and create one called `release`. Add yourself as a **required reviewer**, and under
   **Deployment branches and tags** allow only the tag pattern `v*`.
3. In PowerShell, in the project folder, store the key there. The second command asks for the password; the third for the key's
   password, and prints its fingerprint:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\SteadyOn-keys\steadyon-release.jks")) | gh secret set STEADYON_KEYSTORE_BASE64 --env release
gh secret set STEADYON_STORE_PASSWORD --env release
& "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -list -keystore "$env:USERPROFILE\SteadyOn-keys\steadyon-release.jks" -alias steadyon
gh variable set STEADYON_CERT_SHA256 --env release --body "THE SHA-256 FINGERPRINT"
```

The fingerprint isn't secret. The workflow stops if either app is signed with another key.

Anyone who can change this repository's `main` branch and approve the `release` environment can sign an app as you. Use two-factor sign-in on GitHub.

## Every release

1. In `gradle/libs.versions.toml`, raise `appVersionCode` by one and set `appVersionName`. Push to `main` and wait for CI to pass.
   If a library was added, removed or updated, first write the open-source notices again: see the top of `scripts/licenses.py`.
2. To rehearse without the key, run **Release** by hand on the Actions page.
3. Push the tag:

```powershell
git tag v0.1.0
git push origin v0.1.0
```

4. Approve the run when GitHub asks.
5. Install both files from the draft over the version you use now, and check that your history is still there.
6. Edit the notes, then publish the draft.

| It stops with | Do this |
| --- | --- |
| The tag is ..., but appVersionName is ... | Delete the tag, correct one of the two and tag again |
| appVersionCode ... must be higher | Raise it. Android refuses an update without that |
| No open-source notices | `licenses.txt` is missing from the app. See `scripts/licenses.py` |
| Signed with another key | Don't publish. Check which key is stored in the environment |

## Checking a download

`SHA256SUMS.txt` lists the files' checksums. In a public repository you can also check that a file came from this workflow:

```powershell
gh attestation verify SteadyOn-phone-0.1.0.apk --repo SolfenTheDragon/SteadyOn
```
