# Known debt

Limits and shortcuts we know about, why they exist and what removes them. A pull request that adds one records it here; one that removes it deletes its entry.

| Debt | Why | Removed by |
| --- | --- | --- |
| No Gradle dependency verification (`verification-metadata.xml`). | Dependabot does not update the checksums, so every dependency bump would fail until someone regenerates the file by hand. | Verification once Dependabot supports it, or a workflow that regenerates the file on Dependabot branches. |
| The CI has a single level. | Merge queues are not available on a personal account, so a `ci-full` level would only run after merging. | Splitting into `ci-fast` on pull requests and `ci-full` on `main` once the coverage and release pull requests are merged. |
| No release published yet. | The release workflow is ready but no `vX.Y.Z` tag has been pushed. | The first tag. |
| The app's screenshot tests only record images, they do not compare them. | Pixel output can differ between machines, so a comparison would need a tolerance and baselines kept in sync. | Roborazzi in compare mode against `screenshots/`, with a tolerance. Until then the CI still runs every screen, so a crash in any of them fails the build. |
| The database still has the `Pending` table of the removed report outbox. | Dropping it needs a schema version 3 with an auto-migration, generated and checked by a real build. | A migration that deletes the table, in the next change to the database schema. |
| No Baseline Profile committed yet, and the CI does not compile `:baselineprofile`. | Generating it needs an emulator with KVM. | Running `./gradlew :app:generateBaselineProfile` and committing `app/src/release/generated/baselineProfiles/`; a CI job that compiles the module. |
