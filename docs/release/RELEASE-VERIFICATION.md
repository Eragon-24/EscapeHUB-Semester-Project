# Release and clean-deployment verification (US-058)

Use this checklist for every final release (example: `v0.1.7`). It proves that the published image runs on a machine that has only Docker. Replace `v0.1.7` with the version you release. Tags must be lowercase `vX.Y.Z`; only these start the publish workflow.

## 1. Before tagging

- [ ] All user stories for the release are merged into `main` (no open feature PR that belongs to it).
- [ ] The CI run for the latest commit of `main` is green.
- [ ] `CHANGELOG.md` has the release section, and the distribution default version (`distribution/compose.yaml`, `distribution/.env.example`) is the new tag.

## 2. Create the release tag (PowerShell, from the repository)

```powershell
git checkout main
git pull origin main
git tag -a v0.1.7 -m "EscapeHub v0.1.7"
git push origin v0.1.7
git rev-parse "v0.1.7^{commit}"     # note this commit id for step 6
```

Then create the GitHub Release for the tag (title `v0.1.7`, notes from the changelog).

## 3. GitHub Actions

Open the repository **Actions** tab. The workflow **Build and Publish Docker Image** for tag `v0.1.7` must finish green: job `verify` (JavaScript tests, `mvn verify` with Checkstyle and the build-version/tag check) and job `docker-build-and-publish` (push to GHCR).

## 4. Image in GHCR

The package `ghcr.io/eragon-24/escapehub` must list the tags `v0.1.7`, `0.1.7` and `0.1`. From any machine, without logging in:

```powershell
docker pull ghcr.io/eragon-24/escapehub:v0.1.7
```

## 5. Clean deployment (a machine with only Docker)

Use a new empty folder and **only** the two distribution files, taken from the tag:

```powershell
mkdir escapehub-verify; cd escapehub-verify
Invoke-WebRequest https://raw.githubusercontent.com/Eragon-24/EscapeHUB-Semester-Project/v0.1.7/distribution/compose.yaml -OutFile compose.yaml
Invoke-WebRequest https://raw.githubusercontent.com/Eragon-24/EscapeHUB-Semester-Project/v0.1.7/distribution/.env.example -OutFile .env
# edit .env: set ESCAPEHUB_VERSION=v0.1.7 and your own POSTGRES_PASSWORD
docker compose pull
docker compose up -d
docker compose ps
docker compose logs app | Select-String Flyway
```

Expected: `db` is `healthy`, `app` is `Up`, and the log shows the Flyway migrations (V1–V11 or later) applied and `Started EscapeHubApplication`.

## 6. Health, version and commit

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health        # status: UP
Invoke-RestMethod http://localhost:8080/actuator/info | ConvertTo-Json -Depth 5
```

`build.version` must be `0.1.7` and `git.commit.id.full` must equal the commit id from step 2.

## 7. Browser

Open <http://localhost:8080>, register an account, log in, create a session and open the room.

## 8. Data survives a restart

```powershell
docker compose restart
docker compose down        # without -v: keeps the volume
docker compose up -d
```

Log in again with the same account: the account and sessions must still exist. Do not use `down -v` here; it deletes the data on purpose.

## 9. Clean up

```powershell
docker compose down -v
```

## Result record

| Item | Result | Date / by |
|---|---|---|
| All user stories merged | | |
| Tag `v0.1.7` created | | |
| Workflow green | | |
| Image pulled from clean environment | | |
| `docker compose up` starts app and PostgreSQL | | |
| Flyway migrations completed, health `UP` | | |
| Browser access | | |
| Version and commit in `/actuator/info` match | | |
| Data kept after restart | | |
