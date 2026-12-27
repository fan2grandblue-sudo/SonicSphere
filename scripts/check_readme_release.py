#!/usr/bin/env python3
"""Contrôle automatique README <-> dernière release publiée de Sonic Sphere.

Règle permanente : docs/RELEASE_MAINTENANCE.md.

Le script ne contrôle que la version courante :
  - bloc README entre RELEASE-CURRENT-START et RELEASE-CURRENT-END ;
  - section « Installer sur Android » ;
  - liens APK et liens de release du README hors sections historiques ;
  - existence des liens relatifs du README (documentation synchronisée).

Les références historiques (sections « Nouveautés vX », « Validation vX »,
docs/releases/*, CHANGELOG) ne sont jamais signalées comme des erreurs.
"""

from __future__ import annotations

import argparse
import base64
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

START_MARKER = "<!-- RELEASE-CURRENT-START -->"
END_MARKER = "<!-- RELEASE-CURRENT-END -->"
APK_NAME = "SonicSphere.apk"
SIDECAR_NAME = "SonicSphere.apk.sha256"
HISTORY_HEADING = re.compile(
    r"^##\s+(Nouveautés|Validation|Anciennes versions|Historique)\b", re.IGNORECASE
)


class CheckError(RuntimeError):
    """Erreur bloquante empêchant la vérification."""


def http_open(url: str, token: str | None = None, accept: str | None = None, timeout: int = 120):
    headers = {"User-Agent": "sonicsphere-readme-check/1.0"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if accept:
        headers["Accept"] = accept
    request = urllib.request.Request(url, headers=headers)
    try:
        return urllib.request.urlopen(request, timeout=timeout)
    except urllib.error.HTTPError as exc:
        raise CheckError(f"HTTP {exc.code} pour {url}: {exc.reason}") from exc
    except urllib.error.URLError as exc:
        raise CheckError(f"Requête impossible pour {url}: {exc.reason}") from exc


def api_json(repo: str, path: str, token: str | None):
    with http_open(
        f"https://api.github.com/repos/{repo}{path}", token, "application/vnd.github+json"
    ) as response:
        return json.load(response)


def api_file(repo: str, path: str, ref: str, token: str | None) -> str:
    query = urllib.parse.urlencode({"ref": ref})
    data = api_json(repo, f"/contents/{urllib.parse.quote(path)}?{query}", token)
    if isinstance(data, list) or "content" not in data:
        raise CheckError(f"Fichier {path} introuvable à la référence {ref}")
    return base64.b64decode(data["content"]).decode("utf-8", "replace")


def fetch_text(url: str) -> str:
    with http_open(url, None, "*/*") as response:
        return response.read().decode("utf-8", "replace")


def parse_timestamp(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00")).astimezone(timezone.utc)


def list_releases(repo: str, token: str | None):
    releases = []
    for page in range(1, 6):
        batch = api_json(repo, f"/releases?per_page=100&page={page}", token)
        if not isinstance(batch, list):
            raise CheckError("Réponse inattendue de l'API releases")
        releases.extend(batch)
        if len(batch) < 100:
            break
    return releases


def latest_published_release(repo: str, token: str | None, wait_seconds: int):
    """Release publiée la plus récente (pré-release incluse) avec APK + .sha256."""
    deadline = time.time() + max(0, wait_seconds)
    while True:
        published = [
            r for r in list_releases(repo, token) if not r.get("draft") and r.get("published_at")
        ]
        if not published:
            reason = "aucune release publiée sur GitHub"
            latest = None
        else:
            published.sort(key=lambda r: parse_timestamp(r["published_at"]), reverse=True)
            latest = published[0]
            assets = {
                a.get("name"): a for a in latest.get("assets", []) if a.get("state") == "uploaded"
            }
            if APK_NAME in assets and SIDECAR_NAME in assets:
                return latest
            reason = (
                f"la release publiée la plus récente ({latest.get('tag_name')}) n'a pas encore "
                f"les assets {APK_NAME} et {SIDECAR_NAME} "
                f"(assets présents : {', '.join(sorted(assets)) or 'aucun'})"
            )
        if time.time() >= deadline:
            raise CheckError(reason)
        print(f"Attente des assets de release : {reason} (nouvel essai dans 15 s)", flush=True)
        time.sleep(15)


def sha256_file(path: str) -> tuple[str, int]:
    digest = hashlib.sha256()
    size = 0
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 256), b""):
            digest.update(chunk)
            size += len(chunk)
    return digest.hexdigest(), size


def download_hash(url: str) -> tuple[str, int]:
    digest = hashlib.sha256()
    size = 0
    with http_open(url, None, "application/octet-stream") as response:
        while True:
            chunk = response.read(1024 * 256)
            if not chunk:
                break
            digest.update(chunk)
            size += len(chunk)
    return digest.hexdigest(), size


def remove_history(text: str, current_version: str) -> str:
    """Retire les sections historiques pour ne pas les signaler comme obsolètes."""
    kept = []
    skip = False
    for line in text.splitlines():
        if line.startswith("## "):
            if HISTORY_HEADING.match(line) and current_version not in line:
                skip = True
                continue
            skip = False
        if not skip:
            kept.append(line)
    cleaned = "\n".join(kept)
    return re.sub(
        r"<!--\s*HISTORICAL-START\s*-->.*?<!--\s*HISTORICAL-END\s*-->",
        "",
        cleaned,
        flags=re.DOTALL | re.IGNORECASE,
    )


def extract_block(text: str) -> str:
    start = text.find(START_MARKER)
    if start < 0:
        raise CheckError(f"Marqueur {START_MARKER} absent du README")
    end = text.find(END_MARKER, start + len(START_MARKER))
    if end < 0:
        raise CheckError(f"Marqueur {END_MARKER} absent du README")
    return text[start + len(START_MARKER) : end]


def extract_section(text: str, heading_prefix: str) -> str:
    lines = text.splitlines()
    start = None
    for index, line in enumerate(lines):
        if line.startswith(heading_prefix):
            start = index
            break
    if start is None:
        return ""
    collected = [lines[start]]
    for line in lines[start + 1 :]:
        if line.startswith("## "):
            break
        collected.append(line)
    return "\n".join(collected)


def md_links(text: str):
    return re.findall(r"\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)", text)


def format_size(size: int) -> str:
    return f"{size:,}".replace(",", " ")


def run_check(args) -> int:
    repo = args.repo or os.environ.get("GITHUB_REPOSITORY") or "fan2grandblue-sudo/SonicSphere"
    if "/" not in repo:
        raise CheckError("--repo doit être au format owner/repo")
    token = args.token or os.environ.get("GITHUB_TOKEN")
    if not os.path.isfile(args.readme):
        raise CheckError(f"README introuvable : {args.readme}")
    with open(args.readme, encoding="utf-8") as handle:
        readme = handle.read()
    errors: list[str] = []

    latest = latest_published_release(repo, token, args.wait_seconds)
    tag = latest["tag_name"]
    published = parse_timestamp(latest["published_at"])
    expected_date = published.date().isoformat()
    assets = {
        a["name"]: a for a in latest.get("assets", []) if a.get("state") == "uploaded"
    }
    apk_asset = assets[APK_NAME]
    sidecar_asset = assets[SIDECAR_NAME]
    apk_url = apk_asset["browser_download_url"]
    release_url = f"https://github.com/{repo}/releases/tag/{tag}"
    apk_size = int(apk_asset.get("size") or 0)

    print(
        f"Release publiée la plus récente : {tag} "
        f"({latest['published_at']}, prerelease={latest.get('prerelease')})"
    )
    print(f"APK : {apk_url} ({format_size(apk_size)} octets)")

    expected_apk_url = f"https://github.com/{repo}/releases/download/{tag}/{APK_NAME}"
    if apk_url != expected_apk_url:
        raise CheckError(f"URL inattendue de l'asset APK : {apk_url}")

    sidecar_text = fetch_text(sidecar_asset["browser_download_url"])
    match = re.search(r"\b([0-9a-fA-F]{64})\b", sidecar_text)
    if not match:
        raise CheckError(f"{SIDECAR_NAME} ne contient aucun SHA-256 lisible")
    sha = match.group(1).lower()
    print(f"SHA-256 (asset .sha256) : {sha}")

    digest = (apk_asset.get("digest") or "").lower()
    if digest.startswith("sha256:"):
        if digest.split(":", 1)[1] != sha:
            errors.append(
                f"Le digest GitHub de l'APK ({digest}) diffère du fichier .sha256 ({sha})"
            )
    elif digest:
        errors.append(f"Digest d'asset inattendu : {digest}")
    else:
        print(
            "Avertissement : l'API GitHub ne fournit pas de digest pour cet APK "
            "(vérification par .sha256 et téléchargement)."
        )

    build_info = api_file(repo, "app/build.gradle.kts", tag, token)
    vc_match = re.search(r"versionCode\s*=\s*(\d+)", build_info)
    vn_match = re.search(r'versionName\s*=\s*"([^"]+)"', build_info)
    if not vc_match or not vn_match:
        raise CheckError(
            f"Impossible de lire versionCode/versionName dans app/build.gradle.kts au tag {tag}"
        )
    version_code = int(vc_match.group(1))
    version_name = vn_match.group(1)
    print(f"Source au tag {tag} : versionName={version_name}, versionCode={version_code}")
    if tag != f"v{version_name}":
        errors.append(
            f"Le tag {tag} ne correspond pas à versionName {version_name} (attendu v{version_name})"
        )

    # --- Bloc « Dernière version publiée » ---
    block = extract_block(readme)

    version_m = re.search(r"Version publiée\s*:\s*`([^`]+)`", block)
    if not version_m:
        errors.append("Bloc courant : ligne « Version publiée : `...` » absente")
    elif version_m.group(1) != version_name:
        errors.append(
            f"Bloc courant : version publiée {version_m.group(1)!r} ≠ {version_name!r} "
            f"(dernière release {tag})"
        )

    date_m = re.search(r"Date de publication\s*:\s*(\d{4}-\d{2}-\d{2})", block)
    if not date_m:
        errors.append(f"Bloc courant : date de publication ISO absente (attendu {expected_date})")
    elif date_m.group(1) != expected_date:
        errors.append(
            f"Bloc courant : date de publication {date_m.group(1)} ≠ {expected_date} "
            f"(published_at {latest['published_at']})"
        )

    vc_m = re.search(r"versionCode\s*:\s*(\d+)", block)
    if not vc_m:
        errors.append("Bloc courant : versionCode absent")
    elif int(vc_m.group(1)) != version_code:
        errors.append(f"Bloc courant : versionCode {vc_m.group(1)} ≠ {version_code}")

    sha_m = re.search(r"SHA-256\s*:\s*`([0-9a-fA-F]{64})`", block)
    if not sha_m:
        errors.append("Bloc courant : SHA-256 absent ou mal formé")
    elif sha_m.group(1).lower() != sha:
        errors.append(f"Bloc courant : SHA-256 {sha_m.group(1).lower()} ≠ {sha}")

    size_text = format_size(apk_size)
    if size_text not in block:
        errors.append(f"Bloc courant : taille de l'APK absente (attendu « {size_text} »)")

    block_links = md_links(block)
    if apk_url not in block_links:
        errors.append(f"Bloc courant : lien APK de la release absent ({apk_url})")
    if release_url not in block_links:
        errors.append(f"Bloc courant : lien vers la release GitHub absent ({release_url})")
    notes_path = f"docs/releases/{tag}.md"
    if notes_path not in block_links:
        errors.append(f"Bloc courant : lien vers la fiche de release {notes_path} absent")
    if not os.path.isfile(notes_path):
        errors.append(f"Fiche de release absente du dépôt : {notes_path}")
    else:
        with open(notes_path, encoding="utf-8") as handle:
            notes_text = handle.read()
        if len(notes_text.strip()) < 50 or (
            tag not in notes_text and sha not in notes_text.lower()
        ):
            errors.append(f"Fiche de release {notes_path} vide ou sans référence à {tag} / au SHA-256")
    for link in block_links:
        if link.startswith(("http://", "https://", "mailto:", "#")):
            continue
        target = link.split("#", 1)[0]
        if target and not os.path.exists(target):
            errors.append(f"Bloc courant : lien relatif cassé {target}")

    # --- Section « Installer sur Android » ---
    install = extract_section(readme, "## Installer sur Android")
    if not install:
        errors.append("Section « Installer sur Android » absente du README")
    else:
        install_links = [
            link for link in md_links(install) if "/releases/" in link and link.endswith(APK_NAME)
        ]
        if apk_url not in install_links:
            errors.append(f"Section Installer : lien APK absent ou obsolète (attendu {apk_url})")
        for link in install_links:
            if link != apk_url:
                errors.append(f"Section Installer : lien APK obsolète {link}")
        vc_install = re.search(r"versionCode\s+(\d+)", install)
        if not vc_install:
            errors.append("Section Installer : versionCode absent")
        elif int(vc_install.group(1)) != version_code:
            errors.append(f"Section Installer : versionCode {vc_install.group(1)} ≠ {version_code}")
        install_hashes = [h.lower() for h in re.findall(r"\b[0-9a-fA-F]{64}\b", install)]
        if sha not in install_hashes:
            errors.append(f"Section Installer : SHA-256 attendu absent ({sha})")
        for value in install_hashes:
            if value != sha:
                errors.append(f"Section Installer : SHA-256 obsolète {value} ≠ {sha}")

    # --- Références courantes hors sections historiques ---
    visible = remove_history(readme, version_name)
    for link in md_links(visible):
        if "/releases/" in link and link.endswith(APK_NAME) and link != apk_url:
            errors.append(
                f"Lien APK de téléchargement obsolète hors historique : {link} (attendu {apk_url})"
            )
        tag_link = re.match(
            rf"https://github\.com/{re.escape(repo)}/releases/tag/([^/#?)]+)", link
        )
        if tag_link and tag_link.group(1) != tag:
            errors.append(
                f"Lien de release obsolète hors historique : {link} (attendu {release_url})"
            )

    badge = re.search(r"img\.shields\.io/badge/version-([^)?]+)-[0-9a-fA-F]+", visible)
    expected_badge = version_name.replace("-", "--")
    if not badge:
        errors.append("Badge de version absent du README")
    elif badge.group(1) != expected_badge:
        errors.append(
            f"Badge de version obsolète : {badge.group(1).replace('--', '-')} ≠ {version_name}"
        )

    checked_relative = 0
    for link in md_links(readme):
        if link.startswith(("http://", "https://", "mailto:", "#")):
            continue
        target = link.split("#", 1)[0]
        if not target:
            continue
        checked_relative += 1
        if not os.path.exists(target):
            errors.append(f"Lien relatif cassé dans le README : {target}")

    # --- Vérification de l'APK (asset téléchargé ou fichier local) ---
    actual_sha = None
    actual_size = None
    apk_source = None
    if args.apk_file:
        actual_sha, actual_size = sha256_file(args.apk_file)
        apk_source = f"fichier local {args.apk_file}"
    elif args.download_apk:
        actual_sha, actual_size = download_hash(apk_url)
        apk_source = "téléchargement de l'asset de release"

    if actual_sha is not None:
        print(
            f"Vérification APK ({apk_source}) : {format_size(actual_size)} octets, "
            f"SHA-256 {actual_sha}"
        )
        if actual_sha != sha:
            errors.append(f"SHA-256 de l'APK ({apk_source}) {actual_sha} ≠ {sha}")
        if actual_size != apk_size:
            errors.append(f"Taille de l'APK ({apk_source}) {actual_size} ≠ {apk_size}")
    else:
        print("APK non téléchargé (utiliser --download-apk ou --apk-file pour vérifier le fichier).")

    if errors:
        print("\nÉCHEC — incohérences détectées :", file=sys.stderr)
        for error in errors:
            print(f"  - {error}", file=sys.stderr)
        return 1

    print(
        "\nOK — README, liens APK, SHA-256 et notes de version sont synchronisés "
        f"avec la release publiée {tag}"
    )
    print(
        f"     Version : {version_name} · versionCode : {version_code} · Date : {expected_date} "
        f"· Taille : {size_text} octets"
    )
    print(f"     Liens relatifs vérifiés : {checked_relative}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Vérifie que le README est synchronisé avec la dernière release publiée."
    )
    parser.add_argument("--repo", default=None, help="owner/repo (défaut : GITHUB_REPOSITORY)")
    parser.add_argument("--readme", default="README.md", help="chemin du README (défaut : README.md)")
    parser.add_argument("--token", default=None, help="jeton GitHub (défaut : GITHUB_TOKEN)")
    parser.add_argument(
        "--download-apk", action="store_true", help="télécharge l'APK de la release et vérifie son SHA-256"
    )
    parser.add_argument("--apk-file", default=None, help="vérifie un fichier APK local à la place")
    parser.add_argument(
        "--wait-seconds",
        type=int,
        default=0,
        help="attente maximale des assets si la dernière release publiée n'a pas encore son APK",
    )
    args = parser.parse_args()
    try:
        return run_check(args)
    except CheckError as exc:
        print(f"ÉCHEC — {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
