#!/bin/bash
# Builds the release APK, keeps a versioned copy in ./release (git-ignored), commits and pushes
# the source, then uploads the APK as an asset of the GitHub release v<versionName>.
# APK binaries are never committed to the source tree.
# Stops at the first error, so nothing is committed or uploaded if the build fails.
set -euo pipefail
cd "$(dirname "$0")"
studio_java="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
if [ -d "$studio_java" ]; then export JAVA_HOME="$studio_java"; fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

./gradlew assembleRelease
version=$(sed -n "s/.*versionName '\([^']*\)'.*/\1/p" app/build.gradle)
tag="v$version"
mkdir -p release
apk="release/log-my-gym-$version.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"

git add -A
git diff --cached --quiet || git commit -m "Log My Gym $version"
git push origin HEAD

repo=$(git remote get-url origin | sed -E 's#^(git@github\.com:|https://github\.com/)##; s#\.git$##')
gh release view "$tag" -R "$repo" >/dev/null 2>&1 \
  || gh release create "$tag" -R "$repo" --target "$(git rev-parse HEAD)" -t "Log My Gym $version" -n "Log My Gym $version"
gh release upload "$tag" "$apk" -R "$repo" --clobber

echo "Local APK: $PWD/$apk"
echo "Download:  https://github.com/$repo/releases/download/$tag/$(basename "$apk")"
