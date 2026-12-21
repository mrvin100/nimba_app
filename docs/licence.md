# Licences

Nimba is sold as a subscription per establishment, for whatever period the vendor
chooses (a year, six months, 120 days…). A licence is a small
signed text file (`*.nimba-licence`) that the establishment's administrator
installs in **Administration › Licence**. It is checked on the installation
itself, with no Internet connection: it is valid when the vendor's private key
signed it.

## What a licence grants

| Field | Meaning |
| --- | --- |
| holder | The establishment, shown on the licence screen |
| validFrom / validUntil | The subscription period |
| maxUsers | Ceiling on **active accounts** (every ACTIVE account, invited or not) |

## How an installation behaves

| Situation | Nimba |
| --- | --- |
| No vendor key configured (`nimba.licence.public-key` blank) | Licensing not managed: nothing restricted |
| New installation, no licence | 30-day trial, banner on every page, no account ceiling |
| Licence covers today | Works; banner during its last 30 days |
| Licence ended less than 30 days ago | Grace period: still works, red banner |
| Trial or grace over | **Read-only**: every change is refused (403, `licence.read-only`), reading, signing in, profiles, notifications and installing a licence stay open |

Creating, inviting, importing or reactivating an account beyond `maxUsers` is
refused. The licence lives in the `licence_state` table, so a backup carries it
to a restored server. The latest date the installation has seen is kept too, so
moving the computer's clock back does not reopen an ended licence. The three
durations can be changed with `NIMBA_LICENCE_TRIAL_DAYS`, `NIMBA_LICENCE_GRACE_DAYS`
and `NIMBA_LICENCE_WARNING_DAYS`.

## Vendor: one-time key pair

```bash
./gradlew licenceTool --args="keygen /a/safe/folder"
```

This writes `nimba-licence-private.key` (keep it secret, with a backup: losing
it means no new licence can be issued for existing installations) and
`nimba-licence-public.key`. The API reads the public key from
`nimba.licence.public-key`, set by the `NIMBA_LICENCE_PUBLIC_KEY` environment
variable:

- **Windows app:** paste the content of `nimba-licence-public.key` into the
  `NIMBA_LICENCE_PUBLIC_KEY` variable of the nimba_web repository (Settings ›
  Secrets and variables › Actions › Variables). Every release carries it, and
  publishing refuses to start without it.
- **Server install (Docker):** set `NIMBA_LICENCE_PUBLIC_KEY` in the API
  container's environment.

The public key is not a secret; only the private key is.

## Vendor: issuing a licence

```bash
./gradlew licenceTool --args="issue --key /a/safe/folder/nimba-licence-private.key \
  --holder 'Afriland First Bank Guinée' --from 2027-01-01 --until 2027-12-31 --users 25"
```

Instead of `--until`, give the length: `--days 180` covers 180 days from
`--from` included (until 2027-06-29 here), `--months 6` six months (until
2027-06-30). The warning before the end and the grace period stay 30 days
whatever the length.

When the terminal cannot pass accented letters, write the name in a UTF-8 text
file and use `--holder-file name.txt`. Check a file before sending it:

```bash
./gradlew licenceTool --args="show --public /a/safe/folder/nimba-licence-public.key afriland-first-bank-guin-e-2027-12-31.nimba-licence"
```

A renewal is simply a new licence: the administrator installs it when it starts
(a licence that starts later is refused until its first day).
