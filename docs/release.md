# Releasing a version

One version number covers the API, the web app and the Windows app. A release
is two tags with the same name, the API first.

1. In `nimba_app`, set `version = "X.Y.Z"` in `build.gradle.kts` (merged on
   `main`), then push the tag:

   ```bash
   git tag vX.Y.Z && git push origin vX.Y.Z
   ```

   The Release workflow runs every check and publishes a GitHub release with
   `nimba-api-X.Y.Z.jar` and notes listing the merged pull requests.

2. In `nimba_web`, once that release is out, push the same tag:

   ```bash
   git tag vX.Y.Z && git push origin vX.Y.Z
   ```

   The Desktop app workflow builds the Windows installer with the API at the
   same tag, the web app and every program the server laptop runs, signs the
   update and publishes `Nimba_X.Y.Z_x64_fr-FR.msi` with `latest.json`.
   Installed apps offer the update as soon as they are online.

The Windows app needs a one-time setup first (update signing key, secrets): see
`desktop/README.md` in `nimba_web`, including the `NIMBA_LICENCE_PUBLIC_KEY`
variable that carries the vendor licence key (see `licence.md`).
