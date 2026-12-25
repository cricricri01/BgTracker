#!/bin/sh
# pip install ziglang hearthstone hearthstone_data ; npm i esbuild events
cd "$(dirname "$0")"
npx esbuild src/main.js --bundle --format=iife --global-name=Sim --target=chrome90 --minify --alias:@firestone-hs/reference-data=./src/ref.js --define:process.env.BGSIM_TRACE=undefined --define:process.env.BGSIM_ENGINE=undefined --define:process.platform='"android"' --define:__dirname='""' --outfile=sim.js
