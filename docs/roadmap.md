# Nimba — roadmap

The single reference for what Nimba covers, what is done and what is left. It
replaces the original MVP backlog (`nimba-mvp-backlog.md`), which lived outside
these repositories. Every change is still tracked as `NIMBA-<n>` in its branch
name and commit trailers.

Release checklist: [first-release.md](first-release.md).

Repositories: [nimba_app](https://github.com/mrvin100/nimba_app) (API),
[nimba_web](https://github.com/mrvin100/nimba_web) (web app, Windows app in
`desktop/`), [nimba_infra](https://github.com/mrvin100/nimba_infra) (Docker
Compose and database scripts for a server install).

## Scope

Nimba runs the credit-dossier lifecycle of a bank's directions:

- **DRI** builds the leasing dossier: client, amortization schedule (TA), trades,
  fiche d'analyse (FA), guarantees, bank conditions, then submits it.
- **DCM** reviews it, then after the committee writes the PV, the notification de
  financement, the bons de commande and à livrer, and the FMP; it also runs the
  caution dossiers (SMS, ACF, AFC, PRO).
- **DRC** analyses and scores it pillar by pillar (three pillars, weighted 34/33/33).
- **Comité** decides.
- **Admin** manages accounts, the organisation, signatories, the licence and the
  audit trail.

Every generated document follows the bank's reference models (lot 2, then lots
A to C for the December 2026 models). A piece of information is entered once and
reused by every document that needs it: the objet du financement, the guarantee
convention, the supplier and the leasing contract number live on the dossier, the
client's legal details on the client record.

## Done

| Lot | What | Refs |
| --- | --- | --- |
| 1 | Bug fixes from the December 2026 review (amounts in words, non-GNF trades, …) | NIMBA-86 |
| 3 | TA import: CSV variants (`,` `;` tab, encodings, dates) and Excel workbooks | NIMBA-87 |
| 7 | Playwright end-to-end flows per actor, with screen captures | NIMBA-88 |
| — | One spelling of amounts in words across documents | NIMBA-89 |
| 10, 11 | The nine findings of the flow review (completeness checks, one approval path, accounts picked from the client record, …) | NIMBA-90, NIMBA-91 |
| 8 | Dossier download as a ZIP with its slip | NIMBA-92 |
| 9 | DRC scoring per FA pillar, equal weights | NIMBA-93 |
| 2 | Document conformity with the 13 reference models | NIMBA-94 |
| 5 | Windows app: one DRI laptop is the server, the others connect over a shared Wi-Fi, encrypted daily backups on a USB key, one-click updates | NIMBA-95, NIMBA-96 |
| 6 | Licence: vendor-signed, any duration, checked offline; trial, grace, read-only, account ceiling | NIMBA-97 |
| 12 | Clean-up before production: this roadmap, dead code removed, version 1.0.0, server laptop kept awake | NIMBA-98 |
| 13 | Releases: one `v<version>` tag on both repositories publishes the API and the signed MSI (see `release.md`) | NIMBA-98 |
| 14 | In-app help (« Aide »): French user guide with annotated screen captures, searchable offline | NIMBA-99 |
| — | Security review: session id renewed at login, role matrix test, CSP, dependency updates; releases v1.0.0 to v1.0.4 | NIMBA-101 |
| A | Fiche d'analyse on the bank's December 2026 models: three pillars, ratios with admin-set norms frozen per published sheet, DCM and comité observations with the DRI's answers, rich text (Tiptap) | NIMBA-102 |
| B | Notification de financement (leasing), generated from the final PV; objet du financement and guarantee convention entered once on the dossier | NIMBA-103 |
| C | Supplier referential, bons de commande and à livrer, client share capital and dirigeant's title | NIMBA-104 |
| — | After the comité: signed pieces collected by the DRI (free list, one scan each), DCM check and mise en place, planned repayment from the TA, closing with a note | NIMBA-106 |

## Next

| Lot | What | Status |
| --- | --- | --- |
| — | Release v1.0.5 with lots A to C and the after-comité follow-up | Version PRs open, then the tags |
| — | Leasing contract document generated from the dossier | Waiting on the bank's contract model |
| — | Unpaid instalments: Nimba shows the planned schedule only, actual payments stay in the core-banking software | Not planned |
| — | Code-signing certificate for the MSI (removes the SmartScreen warning) | Deferred |
| 4 | MC2 / MUFFA: the product exists in the catalogue but its schedule import (core-banking format) and FA sections are not built | Waiting on sample files and the FA model |

## Known limits

- The database on the server laptop is not encrypted by Nimba: turn on Windows
  device encryption or BitLocker there. Backups are encrypted.
- Some hotspots isolate their clients, which hides the server from discovery;
  typing its address still works.
- Without a code-signing certificate, Windows SmartScreen warns on first install.
- E-mail is off in the Windows app: activation links are copied from the admin
  screen and handed over by the administrator.
