# Releasing the phone and watch apps

**Actions > Release > Run workflow > Run workflow.** That's all. About 5 minutes later, or 15 if CI hasn't finished yet, the new version is on the
[Releases page](https://github.com/SolfenTheDragon/SteadyOn/releases), with both apps, checksums and notes. Or from a terminal:

```powershell
gh workflow run release.yml
```

It releases what is on `main`. The Apple apps aren't part of it.

**Status (2026-12-31):** `v0.1.2-rc1`, since replaced by `v0.1.2-rc2`, was made on GitHub with the real key, by pushing its tag. Both files were downloaded again and have the right
key, version, checksums and proof of origin. A rehearsal with the button passed too. **Not run yet:** publishing with the button, where the workflow makes
the tag itself, and adding apps to a release made on the website (tried only against a stand-in for GitHub).

## The choices

| Choice | What it does |
| --- | --- |
| bump: `patch` (default), `minor`, `major` | 0.1.2 becomes 0.1.3, 0.2.0 or 1.0.0. You never edit a version number |
| Test version | Makes 0.1.3-rc1, then -rc2. Marked as a pre-release, so people aren't offered it as the latest. Run Release again without this choice to make the real 0.1.3 |
| Only rehearse | Does everything with a throwaway key and publishes nothing. The run's page shows the notes it would write |

**For something people will rely on, make a test version first,** install it over the version you use now, and check that your history is still there.
A published version can't be taken back from a phone, only followed by a newer one.

You can also make a release on GitHub's website: choose a new tag such as `v0.1.3` on `main`. The workflow adds the apps to it, and
keeps the notes you wrote above its own. Until it finishes, that release is public and empty, so the button is better.

## What it does

1. Works out the version from the tags. The number Android compares follows from it: 0.1.3 is 100399, and 0.1.3-rc1 is 100301. See `scripts/release.py`.
2. Runs all CI checks, unless this exact commit already passed them on `main`.
3. Builds both apps without any cache and signs them. The key is available only to this step.
4. Checks both files: signed with the right key, right version, not a debug build, no internet permission, open-source notices inside.
5. Writes the notes from the commit messages since the last release people could install. So **write commit messages that users can read.**
6. Creates the tag and the release. If anything fails before this, nothing is tagged or published: fix it and run it again.

If a library was added, removed or updated, write the open-source notices again first: see the top of `scripts/licenses.py`.

| It stops with | Do this |
| --- | --- |
| Releases are made from main | Choose `main` under "Use workflow from", or merge first |
| ... is lower than ... | You made a tag by hand with an old number. Delete it and use the button |
| The key is not set up | See "Set up, once" |
| Signed with another key | Check which key is stored in the environment. Nothing was published |
| No open-source notices | `licenses.txt` is missing from the app. See `scripts/licenses.py` |

## Checking a download

`SHA256SUMS.txt` lists the checksums. This shows that a file came from this workflow:

```powershell
gh attestation verify SteadyOn-phone.apk --repo SolfenTheDragon/SteadyOn
```

## Set up, once

**Done for this repository on 2026-12-31.** The steps are here for a copy of it, or if the settings are ever lost.

1. Create the key and back it up: "Create the key" in [ANDROID_INSTALL.md](ANDROID_INSTALL.md). Apps signed with it can only ever be
   updated with the same key.
2. On GitHub, open Settings > Environments and create one called `release`. Under **Deployment branches and tags** allow only the
   branch `main` and the tag pattern `v*`. If you add yourself as a **required reviewer**, every release waits until you approve it on the run's page.
3. In PowerShell, in the project folder, store the key there. The second command asks for the password; the third for the key's
   password, and prints its fingerprint:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\SteadyOn-keys\steadyon-release.jks")) | gh secret set STEADYON_KEYSTORE_BASE64 --env release
gh secret set STEADYON_STORE_PASSWORD --env release
& "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -list -keystore "$env:USERPROFILE\SteadyOn-keys\steadyon-release.jks" -alias steadyon
gh variable set STEADYON_CERT_SHA256 --env release --body "THE SHA-256 FINGERPRINT"
```

The fingerprint isn't secret. The workflow stops if either app is signed with another key.

Anyone who can change `main` can release an app as you. Use two-factor sign-in on GitHub.
