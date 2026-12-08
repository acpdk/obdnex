# Known debt

Limits and shortcuts we know about, why they exist and what removes them. A pull request that adds one records it here; one that removes it deletes its entry.

| Debt | Why | Removed by |
| --- | --- | --- |
| No Gradle dependency verification (`verification-metadata.xml`). | Dependabot does not update the checksums, so every dependency bump would fail until someone regenerates the file by hand. | Verification once Dependabot supports it, or a workflow that regenerates the file on Dependabot branches. |
| The CI has a single level. | Merge queues are not available on a personal account, so a `ci-full` level would only run after merging. | Splitting into `ci-fast` on pull requests and `ci-full` on `main` once the coverage and release pull requests are merged. |
| No fuzz or property tests on the OBD and ELM327 parsers. | They read data from an adapter the app does not control; unit tests cover known answers only. | Property tests with random and malformed answers in `core`. |
| No versioned releases yet. | Release signing and checksums are in review. | The release workflow and a first `vX.Y.Z` tag. |
