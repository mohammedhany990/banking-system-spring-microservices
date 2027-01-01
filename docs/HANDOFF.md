# Banking System: work log and handoff

Updated 1 January 2027, Africa/Cairo time.

## Current code and CI

Repository: https://github.com/mohammedhany990/banking-system-spring-microservices

The five-item loan and operations batch is on `main` at code commit `bd6742eac9c8304da7da73700358fc145edbcbbb`. The five item branches each had a successful CI run, including the real-browser journey:

| Item | Merged code commit | Branch CI |
|---|---|---|
| Rejected-loan reason and history | `f910bdac9fb8844aacbaab970dc8dbbfc04e918f` | [run 53122350629](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53122350629) |
| Admin teller withdrawal | `49c84f142c172be70e339cfe650cb1e284582ec1` | [run 53141354329](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53141354329) |
| Manual standing-order destination | `375c8c691b5bf9b0af168ddaae1e40281c037541` | [run 53148187140](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53148187140) |
| Automatic admin loan-queue refresh | `4dd017c42ca87afc0369e7861fbedbf901d15a9d` | [run 53153132619](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53153132619) |
| Enforce installment payment order | `bd6742eac9c8304da7da73700358fc145edbcbbb` | [run 53178512106, attempt 2](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53178512106) |

The installment rule is earliest unpaid first, even before its due date. The service rejects attempts to pay a later installment without changing the balance; the UI locks later rows and shows the previous-installment message in English and Arabic. The updated screenshots were inspected in both languages.

Main's post-merge run [53184331846](https://github.com/mohammedhany990/banking-system-spring-microservices/actions/runs/53184331846) is on the same code SHA. At the last check, build and frontend had passed, the report job failed because the committed report facts had intentionally been held until all five code changes landed, and the end-to-end job was still running. The separate report refresh below is meant to fix that report-facts mismatch. Check the latest Actions run after the report branch is merged.

## Report refresh

The separate `docs/refresh-report-facts` branch starts from the code commit above. `docs/build-report.sh` regenerated `docs/report-facts.json` and `docs/Engineering-Report.pdf` from the source. The PDF documents code commit `bd6742e` and reports 8 business services, 35 controllers, 178 endpoints, 7 databases, 30 tables, 45 migrations, 401 Java tests in 84 classes, and 30 front-end screens.

The PDF is 8 A4 pages. I tightened the appendix row spacing so the final two endpoints no longer spill onto an otherwise nearly empty page, then visually checked all pages. The counts and appendix are readable.

## Open work

- Prepay across multiple loan installments remains open. It needs an amount-entry flow, allocation across installments, and safe transaction/accounting semantics; this batch does not add any of those.
- The separate role-separation work was not started in this batch.

## Run it after pulling

```sh
cd ~/projects/java/banking-system-spring-microservices
git checkout main
git pull --ff-only
docker compose up -d --build
```

No new database migration is needed for the installment-order fix or the report refresh.
