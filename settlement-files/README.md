# Settlement files

The reconciliation job reads `settlement-YYYY-MM-DD.csv` from this folder (set `RECON_INPUT_DIR` to use another).
In a bank this file arrives overnight from the clearing house. Format:

```
reference,amount,currency,status
3f2b9c1e-...,250.00,USD,SETTLED
```

`sample-settlement.csv` shows the format. To try the job, settle a few payments, copy their
references into a file named for today's date, change one amount, add one unknown reference,
and run `POST /api/recon/runs?date=<today>`.
