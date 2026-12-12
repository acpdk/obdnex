# Reproduces the CI locally: `make ci`.
# Needs JDK 17, the Android SDK and Python 3; `security` also needs gitleaks and zizmor on PATH.

GRADLE_TASKS := :core:test :core:koverVerify :transport:testDebugUnitTest :app:testDebugUnitTest \
	:data:lintDebug :transport:lintDebug :app:lintDebug :app:assembleDebug \
	:baselineprofile:compileNonMinifiedReleaseKotlin

.PHONY: ci app security verification-metadata

ci: app security

app:
	./gradlew $(GRADLE_TASKS)
	@# Room writes the schema while compiling; a schema that is not committed fails, and is printed to copy.
	@git add -N data/schemas && git diff --exit-code -- data/schemas
	python3 tools/sim/check.py

security:
	gitleaks git --no-banner --redact --log-opts=--all .
	zizmor --offline .github

# Records the checksum of every dependency the CI and the release build use in gradle/verification-metadata.xml.
# Run it after changing a dependency. A checksum already recorded must not change: Gradle would keep
# the new one as `also-trust`, so the check below fails on any changed sha256 line or new also-trust.
verification-metadata:
	./gradlew --continue --write-verification-metadata sha256 $(GRADLE_TASKS) :app:lintRelease :app:assembleRelease
	@! git diff -U0 HEAD -- gradle/verification-metadata.xml | grep -Eq '^-[^-].*sha256|^\+[^+].*also-trust' \
		|| { echo 'An existing checksum changed; check the dependency before trusting it.'; exit 1; }
