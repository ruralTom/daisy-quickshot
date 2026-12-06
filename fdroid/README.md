# A self-hosted F-Droid repository

This directory is a small, signed F-Droid repo containing Quick Shot's own release APKs.
It exists because sideloading means no updates: the F-Droid client will do that job once
it knows about a repo.

```
repo_url: https://ruraltom.github.io/daisy-quickshot/fdroid/repo
```

Published by GitHub Pages straight from this directory (Pages source: `main`, root).
The generated files in `repo/` are committed so Pages can serve them; everything else
here is source for the generator.

## Adding it on a phone

1. Install the [F-Droid client](https://f-droid.org/F-Droid.apk).
2. Settings → Repositories → **+**, enter the URL above.
3. When it asks for a fingerprint, it should read:

   ```
   E8D64E29A26BC27A37D5352150E2E2B6D6459219D693C0317ADA587F791119AF
   ```

   If it does not, the address was tampered with — stop.
4. Search `Daisy` and install. From then on the client handles updates.

## Releasing a new version

```
./build.sh                              # VERSION_CODE=9 VERSION_NAME=0.4.5 ./build.sh
./fdroid/publish.sh                     # copies dist/*.apk, rebuilds and re-signs the index
git add fdroid && git commit -m "fdroid: 0.4.5" && git push
```

`archive_older: 2` keeps the latest three versions in the repo and moves nothing
else; the APKs are ~190 KB, so it stays small.

## The signing key

```
/home/tom/.local/opt/apkkeys/quickshot-repo.p12
```

This is the **repository** key (it signs the index), not the app key
(`keystore/daisy-quickshot.jks`, which signs the APKs). It must never be committed and
must not be lost: a new key changes the fingerprint and every user has to remove and
re-add the repo. Back it up wherever the app keystore is backed up.

`config.yml` contains that key's password (`keystorepass`) and is therefore gitignored
too. Recreating it from scratch is possible — copy the template from
`fdroid init` and set the same keys — but only worth doing on a new machine.

## Notes

- The app's own once-a-day GitHub check is harmless here; the client's update is the
  real one. Tap the banner out of habit and you will install the same bytes.
- `metadata/com.daisy.quickshot.yml` drives the listing text. `fdroid update -c` will
  regenerate it from the APK if you delete it, so edit rather than delete.
- Nothing in this repo is built from source — these are the same signed APKs attached
  to the GitHub releases. That is what the repo key vouches for.
