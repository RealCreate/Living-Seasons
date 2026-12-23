#!/usr/bin/env bash
# Rebuilds the Living Worlds pack for every version group from that version's own vanilla files.
# Needs Java 25, python3, curl and unzip. Downloads go to a temporary folder.
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
manifest="$work/manifest.json"
curl -s https://piston-meta.mojang.com/mc/game/version_manifest_v2.json -o "$manifest"
# Only 26.4 is being developed; LS_GROUPS="26.3:26.3" builds another group.
# group -> the Minecraft version whose files it is built from (the group's oldest; later patches share the format)
for pair in ${LS_GROUPS:-26.4:26.4.1}; do
	group=${pair%%:*}; mc=${pair##*:}
	dir="$work/$mc"; mkdir -p "$dir"
	url=$(python3 -c "import json,sys;print([v['url'] for v in json.load(open('$manifest'))['versions'] if v['id']=='$mc'][0])")
	server=$(curl -s "$url" | python3 -c "import json,sys;print(json.load(sys.stdin)['downloads']['server']['url'])")
	curl -s -o "$dir/server.jar" "$server"
	inner=$(unzip -Z1 "$dir/server.jar" | grep 'META-INF/versions/.*\.jar$' | head -1)
	unzip -qo "$dir/server.jar" "$inner" -d "$dir/x"
	unzip -qo "$dir/x/$inner" 'data/minecraft/*' -d "$dir"
	(cd "$dir" && java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports --output "$dir/out" > /dev/null)
	format=$(unzip -p "$dir/server.jar" version.json | python3 -c "import json,sys;print(json.load(sys.stdin)['pack_version']['data_major'])")
	for pack in ":" "_v2:_v2"; do
		python3 "tools/worldgen/build_worldgen${pack%%:*}.py" "$dir/data/minecraft" "$dir/out/reports/biome_parameters/minecraft/overworld.json" \
			"src/compat/$group/main/resources/resourcepacks/living_worlds${pack##*:}" "$format"
	done
	if [ "$group" = 26.4 ]; then
		# Lives in the v2 pack, which was just written from scratch.
		python3 tools/worldgen/villages.py "$dir/data/minecraft"
		python3 tools/worldgen/biomes_bop.py "$dir/data/minecraft" "$dir/out/reports/biome_parameters/minecraft/overworld.json" \
			"src/compat/$group/main/resources/resourcepacks/living_worlds_bop" "$format"
		python3 tools/worldgen/end.py "$dir/data/minecraft" "src/compat/$group/main/resources/resourcepacks/living_worlds_v2" \
			"src/compat/$group/main/resources/resourcepacks/living_worlds_bop"
		python3 tools/worldgen/towns_and_towers.py "src/compat/$group/main/resources/resourcepacks/living_worlds_v2" \
			"src/compat/$group/main/resources/resourcepacks/living_worlds_towns"
	fi
	echo "built $group from $mc (data format $format)"
done
rm -rf "$work"
