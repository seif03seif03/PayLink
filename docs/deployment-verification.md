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

The two test projects were stopped with their volumes retained.

On 2026-12-18, the GitHub Actions deployment job ran on the registered Windows
self-hosted runner labelled `paylink-deploy` and completed successfully. The
runner used Git Bash on its PATH and the deployment port was set to 18080.
The job built the release images, deployed the Compose stack and ran the
deployment script's health checks. The runner must remain online for future
push-to-main deployments.
