# TDD evidence

These are three small, distinct mock-biller features developed on the deliverables
branch. Each test was run and observed failing before its test commit; the focused
tests passed after the implementation and again after cleanup. They do not establish
that the earlier payment modules were developed with TDD.

| Feature | Failing test commit | Implementation commit | Cleanup commit |
| --- | --- | --- | --- |
| ElectroCo mock refusal | `11b93f6` | `6038745` | `1fea5a2` |
| AquaCo mock refusal | `33f5874` | `f65ccf3` | `6f7f53a` |
| AquaCo status keeps the biller reference | `901ccf6` | `7e90d58` | `5573d6b` |

Run the current mock tests from the repository root with:

```sh
python -m unittest discover -s mock-billers -p 'test_*.py'
```

The red commits intentionally contain a failing test. A checkout of the latest
branch contains the corresponding implementations and cleanup.
