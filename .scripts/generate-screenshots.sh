#!/bin/sh

TMPDIR=`mktemp -d`
trap 'rm -rf $TMPDIR' EXIT INT
ANDROID=${ANDROID-~/android/sdk/cmdline-tools/latest/bin/android}

set -ex

FQNS=""
for fqn in $( $ANDROID preview list :app --all ) ; do
    FQNS="${FQNS} --fqn=${fqn}"
done
$ANDROID preview render :app -o $TMPDIR $FQNS

# 0: phone
# copied from real screenshots
#cp $TMPDIR/alzwded/pdftextextractor/*/*_0.png fastlane/metadata/android/en-US/images/phoneScreenshots/

# 1: phone, ro
# skipped, didn't set up romanian language fastlane

# 2: 7 inch tablet portrait
cp $TMPDIR/alzwded/pdftextextractor/*/*_2.png fastlane/metadata/android/en-US/images/sevenInchScreenshots/

# 3: 10 inch tablet landscape
cp $TMPDIR/alzwded/pdftextextractor/*/*_3.png fastlane/metadata/android/en-US/images/tenInchScreenshots/
