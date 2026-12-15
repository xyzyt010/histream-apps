#!/usr/bin/env python3
"""Regenerate Kotlin Servers.kt from shared-spec/servers.json (Simplex catalogue)."""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
SERVERS_JSON = ROOT / "shared-spec/servers.json"
OUT = ROOT / "apps/kotlin-nuvio/composeApp/src/commonMain/kotlin/dpdns/histream/nuvio/Servers.kt"


def esc(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "${'$'}")


def main():
    data = json.loads(SERVERS_JSON.read_text())
    srv = data["servers"]
    lines = [
        "package dpdns.histream.nuvio",
        "",
        "// Generated from shared-spec/servers.json (Simplex, 43 servers). Regenerate with scripts/gen_servers_kt.py",
        "data class EmbedServer(",
        "    val key: String, val name: String, val description: String, val quality: String, val languages: String,",
        "    val supportsMovie: Boolean, val supportsTv: Boolean, val kind: String,",
        "    val probeable: Boolean, val unreliable: Boolean, val anime: Boolean, val animeOnly: Boolean,",
        "    val encdecKey: String?, val priority: Int, val movieUrl: String, val tvUrl: String,",
        ")",
        "",
        'const val SIMPLEX_BACKEND = "https://simplex.yellod.dpdns.org"',
        'const val IFRAME_ALLOW = "autoplay; fullscreen *; picture-in-picture *; encrypted-media *; clipboard-write *"',
        "",
        "val SERVERS: List<EmbedServer> = listOf(",
    ]
    for s in srv:
        enc = f'"{esc(s["encdecKey"])}"' if s.get("encdecKey") else "null"

        def b(x):
            return "true" if x else "false"

        lines.append(
            f'    EmbedServer("{esc(s["key"])}", "{esc(s["name"])}", "{esc(s.get("description") or "")}", '
            f'"{esc(s.get("quality") or "HD")}", "{esc(s.get("languages") or "")}", {b(s["supportsMovie"])}, '
            f'{b(s["supportsTv"])}, "{esc(s["kind"])}", {b(s.get("probeable"))}, {b(s.get("unreliable"))}, '
            f'{b(s.get("anime"))}, {b(s.get("animeOnly"))}, {enc}, {s["priority"]}, '
            f'"{esc(s["movieUrl"])}", "{esc(s["tvUrl"])}"),'
        )
    lines += [
        ")",
        "",
        "fun slugify(title: String): String =",
        "    title.lowercase().replace(Regex(\"[^a-z0-9]+\"), \"-\").trim('-')",
        "",
        'fun serverUrl(server: EmbedServer, type: String, id: Int, season: Int = 1, episode: Int = 1, title: String = "", year: String = "", backendBase: String = SIMPLEX_BACKEND): String {',
        '    val tpl = if (type == "movie") server.movieUrl else server.tvUrl',
        '    if (tpl.isEmpty()) return ""',
        "    var u = tpl",
        '        .replace("{tmdbId}", id.toString())',
        '        .replace("{season}", season.toString())',
        '        .replace("{episode}", episode.toString())',
        '        .replace("{year}", year)',
        '        .replace("{slug}", slugify(title))',
        '        .replace("{title}", urlEnc(title))',
        "    if (u.startsWith(\"/\")) u = backendBase.trimEnd('/') + u",
        "    return u",
        "}",
        "",
        "fun serversFor(type: String, anime: Boolean = false): List<EmbedServer> {",
        '    val base = SERVERS.filter { if (type == "movie") it.supportsMovie else it.supportsTv }',
        "    // Anime-only servers sort first for anime titles, last otherwise; self-hosted stays available.",
        "    return base.sortedBy { s ->",
        "        when {",
        '            s.key == "self-hosted" -> 1000',
        "            anime && s.animeOnly -> 0",
        "            !anime && s.animeOnly -> 900",
        "            anime && s.anime -> 1",
        "            else -> 10 + s.priority",
        "        }",
        "    }",
        "}",
    ]
    OUT.write_text("\n".join(lines) + "\n")
    print(f"Wrote {len(srv)} servers to {OUT}")


if __name__ == "__main__":
    main()
