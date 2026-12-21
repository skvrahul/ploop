.PHONY: test apk release

JAVA_HOME ?= $(HOME)/.sdkman/candidates/java/current
ANDROID_HOME ?= $(HOME)/Library/Android/sdk

test:
	JAVA_HOME="$(JAVA_HOME)" ANDROID_HOME="$(ANDROID_HOME)" \
		./gradlew :shared:jvmTest :androidApp:testDebugUnitTest

apk:
	JAVA_HOME="$(JAVA_HOME)" ANDROID_HOME="$(ANDROID_HOME)" \
		./gradlew :androidApp:assembleDebug

release:
	JAVA_HOME="$(JAVA_HOME)" ANDROID_HOME="$(ANDROID_HOME)" \
		./gradlew :androidApp:assembleRelease
