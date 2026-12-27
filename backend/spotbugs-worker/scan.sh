#!/bin/sh
set -eu
mkdir -p /work/bytecode /work/empty
find /input -type f -name '*.java' -print0 |
    xargs -0 javac -J-Xmx256m -proc:none -implicit:none --release 21 -encoding UTF-8 \
        -classpath /work/empty -sourcepath /work/empty -d /work/bytecode >/dev/null 2>&1 || exit 20
java -Xmx320m -cp '/opt/spotbugs/*' edu.umd.cs.findbugs.LaunchAppropriateUI \
    -textui -xml:withMessages -output /work/report.xml /work/bytecode >/dev/null 2>&1 || exit 21
head -c 2000000 /work/report.xml
