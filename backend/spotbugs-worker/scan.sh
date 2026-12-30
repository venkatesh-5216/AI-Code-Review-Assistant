#!/bin/sh
set -eu
mkdir -p /work/input /work/bytecode /work/empty
head -c 9437185 > /work/sources.zip
[ "$(wc -c < /work/sources.zip)" -le 9437184 ] || exit 22
(cd /work/input && jar xf /work/sources.zip) || exit 22
find /work/input -type f -name '*.java' -print0 |
    xargs -0 javac -J-Xmx256m -proc:none -implicit:none --release 21 -encoding UTF-8 \
        -Xmaxerrs 20 -classpath /work/empty -sourcepath /work/empty -d /work/bytecode \
        >/dev/null 2>/work/compiler.log || {
    head -c 32768 /work/compiler.log
    exit 20
}
java -Xmx320m -cp '/opt/spotbugs/*' edu.umd.cs.findbugs.LaunchAppropriateUI \
    -textui -xml:withMessages -output /work/report.xml /work/bytecode >/dev/null 2>&1 || exit 21
head -c 2000000 /work/report.xml
