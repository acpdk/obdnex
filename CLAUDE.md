# Rules for AI agents

This repository is meant to be public. These rules apply to every change, commit, issue and pull request.

## Privacy

Never commit, or write in issues, PRs or CI logs:

- Local paths (`/home/...`, `C:\Users\...`), machine names or system users.
- IP addresses, internal domains or ports of our own services.
- Personal emails. Commits use the GitHub `noreply` address.
- Secrets: tokens, API keys, SSH/GPG keys, passwords, `.env` files, credentials.
- Fragments of private conversations or third-party data.

Use placeholders such as `example.com` and `.env.example` instead. If a secret leaks, say so at once: it must be revoked before the history is cleaned.

## Pull requests

- One small PR per topic, on its own branch, merged with squash.
- Titles and squash messages follow Conventional Commits (`feat:`, `fix:`, `docs:`, `ci:`, `chore:`).
- Before opening or merging a PR, audit the diff for bugs, design flaws, simplifications, performance, security and private data. Apply only what is worthwhile, keep existing comments, and summarise the audit in the PR description.
- CI must be green. An agent never merges without the maintainer's explicit confirmation.

## CI

- Minimal `GITHUB_TOKEN` permissions (`contents: read` by default).
- Actions pinned by full commit SHA, with the version in a comment.
- No self-hosted runners, and never run untrusted PR code under `pull_request_target`.
