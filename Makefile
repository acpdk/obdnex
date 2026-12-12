# Reproduces the CI locally: `make ci`.
# Needs JDK 17, the Android SDK and Python 3; `security` also needs gitleaks and zizmor on PATH.

GRADLE_TASKS := :core:test :core:koverVerify :app:testDebugUnitTest \
	:data:lintDebug :transport:lintDebug :app:lintDebug :app:assembleDebug

.PHONY: ci app security verification-metadata

ci: app security

app:
	./gradlew $(GRADLE_TASKS)
	python3 tools/sim/check.py

security:
	gitleaks git --no-banner --redact --log-opts=--all .
	zizmor --offline .github

# Records the checksum of every dependency the CI and the release build use in gradle/verification-metadata.xml.
# Run it after changing a dependency; existing checksums must not change, only new ones may be added.
verification-metadata:
	./gradlew --write-verification-metadata sha256 $(GRADLE_TASKS) :app:lintRelease :app:assembleRelease
	@! git diff -U0 -- gradle/verification-metadata.xml | grep -E '^-[^-]' | grep -q 'sha256' \
		|| { echo 'An existing checksum changed; check the dependency before trusting it.'; exit 1; }
