# Reproduces the CI locally: `make ci`.
# Needs JDK 17, the Android SDK and Python 3; `security` also needs gitleaks and zizmor on PATH.

GRADLE_TASKS := :core:test :core:koverVerify :app:testDebugUnitTest \
	:data:lintDebug :transport:lintDebug :app:lintDebug :app:assembleDebug \
	:baselineprofile:compileNonMinifiedReleaseKotlin

.PHONY: ci app security

ci: app security

app:
	./gradlew $(GRADLE_TASKS)
	@# Room writes the schema while compiling; a schema that is not committed fails, and is printed to copy.
	@git add -N data/schemas && git diff --exit-code -- data/schemas
	python3 tools/sim/check.py

security:
	gitleaks git --no-banner --redact --log-opts=--all .
	zizmor --offline .github
