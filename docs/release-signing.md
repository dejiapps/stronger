# Release signing

Every release of `com.dejiapps.stronger` has to be signed with the same key. Android refuses an update
signed with another one, and the only way past that is to uninstall the app, which erases its data. So the
key is made once, before the first release, and kept for good.

The key belongs on your own computer, in a backup, and in this repository's Actions secrets. Never put the
key file or its password in the repository, in a chat or in a message to Claude. Nothing below needs that.

## One-time setup

Run these on your own computer, in a terminal (on Windows, Git Bash). You need a JDK for `keytool`, and the
[GitHub CLI](https://cli.github.com) signed in as the owner of `dejiapps/stronger` (`gh auth login`). The
commands name the repository because in a clone of a fork `gh` may pick the one it was forked from.

1. **Make the key.** `keytool` asks for a new password twice; nothing shows while you type. Make up a long one
   in your password manager. `CN=Stronger` is the name in the certificate, which anyone with the APK can read.

   ```bash
   mkdir -p ~/keystores
   keytool -genkeypair -keystore ~/keystores/stronger-release.p12 -storetype PKCS12 \
     -alias stronger -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Stronger"
   ```

2. **Back it up.** Keep a copy of `stronger-release.p12` somewhere other than this computer, and the password
   in your password manager. GitHub never shows a secret again, so its copy is not a backup. If you lose the
   key, no phone with the app can be updated.

3. **Give GitHub the key.** The first command sends the file straight to GitHub. The two password commands ask
   for the value: paste the password from step 1 both times (this kind of key file has one password for both).

   ```bash
   base64 < ~/keystores/stronger-release.p12 | tr -d '\n' | gh secret set STRONGER_KEYSTORE_BASE64 --repo dejiapps/stronger
   gh secret set STRONGER_KEY_ALIAS --repo dejiapps/stronger --body stronger
   gh secret set STRONGER_STORE_PASSWORD --repo dejiapps/stronger
   gh secret set STRONGER_KEY_PASSWORD --repo dejiapps/stronger
   gh secret list --repo dejiapps/stronger    # shows the four names, never the values
   ```

4. **Note the fingerprint**, so you can recognise the key later. It isn't secret: it can be read from every APK.

   ```bash
   keytool -list -v -keystore ~/keystores/stronger-release.p12 -alias stronger | grep SHA256
   ```

5. **Turn the workflows on.** GitHub switches workflows off in a fork. Open the
   [Actions tab](https://github.com/dejiapps/stronger/actions), accept the prompt to enable them if there is
   one, then choose **E2E** and **Warm caches** in the list on the left and press **Enable workflow** on each.
   Without E2E, pull requests aren't tested and `scripts/ship.sh` refuses to merge.

## The first release

With the setup done and everything merged into `master`:

```bash
scripts/release.sh --publish --ci --notes "First release as com.dejiapps.stronger."
```

This raises the version (1.0.14 becomes 1.0.15), commits it and pushes `master`; GitHub then tests, builds,
signs, tags and publishes. A Claude cloud session can run it too, since it never touches the key.

- `--notes` (or `--notes-file`) is needed this once: without an earlier release tag there is no telling which
  commits are new. Later releases fall back to the commit subjects.
- There is no earlier certificate to compare with. The **publish** job prints the new one instead: check that it
  is the fingerprint from step 4 (written there without colons, in small letters).
- End-to-end tests 8 and 23 update the app from an earlier release, so they pass without doing anything this
  once. From the second release on they do their work.
- If **publish** fails because a secret is missing or wrong, set it again and choose **Re-run failed jobs** on
  that run. Don't raise the version again.

A phone that already has `com.dejiapps.stronger` signed with another key, such as a release build you installed
yourself without `keystore.properties`, can't take this release over it. Save a backup in the app, uninstall,
install the release, and restore the backup.

## How later releases are checked

The new version number reaching `master` starts the workflow (`.github/workflows/release.yml`), and the tag is
created with the release. Claude cloud sessions can't push tags, so don't add a tag push to this path. It also
means a pull request that changes `versionName` would release when merged, so the E2E checks fail one that
changes it or `versionCode`: leave the version to `release.sh`.

The workflow refuses to publish an APK whose certificate differs from the previous release's. It signs the watch app (`stronger-wear-X.Y.Z.apk`) with the same key and refuses to publish if the two certificates differ, since a phone app and a watch app with different keys can't talk to each other.

## Releasing from your own computer (optional)

`scripts/release.sh --publish` without `--ci` builds, signs and publishes from a Linux computer that has the key.
It reads `keystore.properties` in the repository's root, which git ignores:

```properties
storeFile=/home/you/keystores/stronger-release.p12
storePassword=...
keyAlias=stronger
keyPassword=...
```

Write that file in an editor rather than with a command, which would leave the password in your shell's history.
Without it Gradle signs with the computer's debug key, and the script refuses to publish: as a first release
outright, later because the certificate doesn't match. The workflow then sees the release already exists and
doesn't publish a second one.

## Who can use the key

Secrets are not given to pull requests from forks, and the workflow only runs when `master` or a `v*` tag is
pushed, which needs write access to the repository. Anyone with write access could still change a workflow to
read the secrets, so keep write access to people you trust.

To stop cloud builds, delete the secrets: `gh secret delete STRONGER_KEYSTORE_BASE64 --repo dejiapps/stronger`
(and the other three).
