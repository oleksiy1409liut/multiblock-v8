#!/bin/sh
# Usage: ./build.sh Mindustry.jar multicrafter.jar Pollution.jar   (JDK needed; dx/dalvik-exchange adds Android support)
set -e
rm -rf build && mkdir -p build/classes
javac --release 8 -nowarn -encoding utf8 -classpath "$1:$2:$3" -d build/classes src/multiblock/*.java
cp -r mod.hjson content sprites build/classes/
[ -f icon.png ] && cp icon.png build/classes/ || true
(cd build/classes && jar cf ../Multiblock-desktop.jar .)
DX=$(command -v dalvik-exchange || command -v dx || true)
if [ -n "$DX" ]; then
    "$DX" --dex --min-sdk-version=26 --output=build/classes.dex build/Multiblock-desktop.jar
    cp build/Multiblock-desktop.jar build/Multiblock.jar
    (cd build && jar uf Multiblock.jar classes.dex)
fi
