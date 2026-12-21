# First release and laptop test (v1.0.0)

The steps left to the repository owner, in order. Everything else is merged.

## 1. Keys (once)

1. **Licence key**, in `nimba_app`:

   ```bash
   ./gradlew licenceTool --args="keygen C:\NimbaKeys"
   ```

   Keep `nimba-licence-private.key` safe, with a copy. Paste the content of
   `nimba-licence-public.key` into the `NIMBA_LICENCE_PUBLIC_KEY` variable of
   `nimba_web` (Settings › Secrets and variables › Actions › Variables).
2. **Update signing key**, in `nimba_web/desktop`: `npm ci`, then
   `npx tauri signer generate -w nimba-desktop.key`. Add the secrets
   `TAURI_SIGNING_PRIVATE_KEY` and `TAURI_SIGNING_PRIVATE_KEY_PASSWORD`, and the
   variable `TAURI_UPDATER_PUBKEY` (see `desktop/README.md`).

## 2. Publish

1. `git tag v1.0.0 && git push origin v1.0.0` in `nimba_app`; wait for its
   release.
2. The same in `nimba_web`. `Nimba_1.0.0_x64_fr-FR.msi` appears in its
   Releases.

## 3. Test on two laptops (made-up data first)

Personal laptops only, on a shared Wi-Fi or a phone hotspot, never the bank's
network.

1. Copy the MSI to the USB key.
2. **Laptop A:** install, choose « Ce portable garde les données (serveur) »,
   set a backup passphrase (write it down), allow Nimba in the firewall on
   private networks. Turn on device encryption or BitLocker.
3. **Laptop B:** install, choose « Me connecter au serveur de ma direction »,
   check that the code matches the one on A, then sign in.
4. Create the administrator on A, invite a DRI user, open a dossier from B.
5. **Backup:** plug the USB key into A, click « Sauvegarder maintenant », then
   on a third laptop choose « Restaurer une sauvegarde et devenir serveur ».
6. **Licence:** issue one and install it in Administration › Licence:

   ```bash
   ./gradlew licenceTool --args="issue --key C:\NimbaKeys\nimba-licence-private.key \
     --holder 'Afriland First Bank Guinée' --from 2027-01-01 --months 12 --users 25"
   ```

## Before real client data

- The bank's written agreement to keep client data on these laptops.
- Encryption on the server laptop, and the backup passphrase kept somewhere
  safe: without it no backup can be read.
