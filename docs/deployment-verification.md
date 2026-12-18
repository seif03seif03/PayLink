# Local deployment verification

On 2026-12-18, the release images were built locally with the same three Docker
build commands used in the workflow. `docker compose ... config --quiet` and
`bash -n scripts/deploy.sh` passed. The deployment script was run in an isolated
Compose project on port 18081 with a fresh PostgreSQL volume: all five long-running
services became healthy, demo data loaded, and `scripts/smoke-demo.py` completed
payments through ElectroCo v2, AquaCo and TopUpNet.

In a separate isolated project on port 18080, a release tag switch using the
documented rollback command passed the health check, and the database retained
the three test payments. The two sets of test tags pointed to the same image
contents; this checks the operational tag-switch procedure, not compatibility
between different application versions or database migrations.

The two test projects were stopped with their volumes retained. This local test
does not establish that GitHub Actions has a registered, online `paylink-deploy`
runner, that the `production` environment has no pending approval, or that a push
to `main` has deployed. Those are team/repository setup and live verification
steps. The workflow must be merged into `main` before a push there can run it.
