use crate::mods::{
    self, download_to_file, extract_google_drive_confirm_url, http_client,
    normalize_download_url, GameVersion,
};
use regex::Regex;
use reqwest::blocking::Client;
use serde::Deserialize;
use std::collections::{HashMap, HashSet};
use std::fs::{self, File};
use std::io::{Read, Write};
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;
use zip::ZipArchive;

const VERSION_MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const ADOPTIUM_JRE21_API: &str =
    "https://api.adoptium.net/v3/assets/latest/21/hotspot?os=windows&architecture=x64&image_type=jre";
const ADOPTIUM_JRE25_API: &str =
    "https://api.adoptium.net/v3/assets/latest/25/hotspot?os=windows&architecture=x64&image_type=jre";
const CREATE_NO_WINDOW: u32 = 0x0800_0000;

pub fn appdata_dir() -> PathBuf {
    std::env::var_os("APPDATA")
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."))
}

pub fn catalyst_dir(version: GameVersion) -> PathBuf {
    appdata_dir().join("Catalyst").join(version.mc_version())
}

pub fn mods_dir(version: GameVersion) -> PathBuf {
    catalyst_dir(version).join("mods")
}

pub fn official_minecraft_dir() -> PathBuf {
    appdata_dir().join(".minecraft")
}

pub fn is_game_files_ready(version: GameVersion) -> bool {
    let mc_ver = version.mc_version();
    let fab_ver = version.fabric_loader_version();
    let base = catalyst_dir(version);
    let client_jar = base
        .join("versions")
        .join(mc_ver)
        .join(format!("{mc_ver}.jar"));
    let fabric_json = base
        .join("versions")
        .join(format!("fabric-loader-{fab_ver}-{mc_ver}"))
        .join(format!("fabric-loader-{fab_ver}-{mc_ver}.json"));
    client_jar.is_file() && fabric_json.is_file()
}

#[derive(Deserialize)]
struct VersionManifestV2 {
    versions: Vec<ManifestVersionEntry>,
}

#[derive(Deserialize)]
struct ManifestVersionEntry {
    id: String,
    url: String,
}

#[derive(Deserialize)]
struct VanillaVersionJson {
    downloads: VanillaDownloads,
    #[serde(rename = "assetIndex")]
    asset_index: AssetIndexInfo,
    #[serde(default)]
    libraries: Vec<VanillaLibrary>,
}

#[derive(Deserialize)]
struct VanillaDownloads {
    client: DownloadArtifact,
}

#[derive(Deserialize, Clone)]
struct DownloadArtifact {
    path: Option<String>,
    url: String,
    #[serde(default)]
    size: u64,
}

#[derive(Deserialize)]
struct AssetIndexInfo {
    id: String,
    url: String,
}

#[derive(Deserialize)]
struct AssetIndexJson {
    objects: HashMap<String, AssetObject>,
}

#[derive(Deserialize, Clone)]
struct AssetObject {
    hash: String,
    #[serde(default)]
    size: u64,
}

#[derive(Deserialize)]
struct VanillaLibrary {
    #[serde(default)]
    name: String,
    #[serde(default)]
    downloads: Option<LibraryDownloads>,
    #[serde(default)]
    rules: Vec<RuleEntry>,
}

#[derive(Deserialize)]
struct LibraryDownloads {
    artifact: Option<DownloadArtifact>,
    #[serde(default)]
    classifiers: HashMap<String, DownloadArtifact>,
}

#[derive(Deserialize)]
struct RuleEntry {
    action: String,
    os: Option<RuleOs>,
}

#[derive(Deserialize)]
struct RuleOs {
    name: Option<String>,
    arch: Option<String>,
}

#[derive(Deserialize)]
struct FabricProfileJson {
    #[serde(rename = "mainClass")]
    main_class: String,
    #[serde(default)]
    libraries: Vec<FabricLibrary>,
}

#[derive(Deserialize)]
struct FabricLibrary {
    name: String,
    #[serde(default)]
    url: Option<String>,
}

#[derive(Deserialize)]
struct AdoptiumAsset {
    binary: AdoptiumBinary,
}

#[derive(Deserialize)]
struct AdoptiumBinary {
    package: AdoptiumPackage,
}

#[derive(Deserialize)]
struct AdoptiumPackage {
    link: String,
}

#[derive(Deserialize)]
pub struct GitHubRelease {
    pub tag_name: String,
    #[serde(default)]
    pub assets: Vec<GitHubAsset>,
}

#[derive(Deserialize)]
pub struct GitHubAsset {
    pub name: String,
    pub browser_download_url: String,
}

#[derive(Clone)]
struct ResolvedLib {
    rel_path: String,
    url: String,
    size: u64,
}

#[derive(Clone)]
struct NativeArchiveTask {
    rel_path: String,
    url: String,
    size: u64,
}

pub fn parse_github_repo(input: &str) -> Option<String> {
    let t = input.trim().trim_end_matches('/');
    if t.is_empty() {
        return None;
    }
    if let Ok(re) = Regex::new(r"^([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)$") {
        if let Some(caps) = re.captures(t) {
            return caps.get(1).map(|m| m.as_str().to_string());
        }
    }
    if let Ok(re) = Regex::new(r"(?i)^https?://github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)(?:/releases.*)?$") {
        if let Some(caps) = re.captures(t) {
            return caps.get(1).map(|m| m.as_str().trim_end_matches(".git").to_string());
        }
    }
    None
}

pub fn fetch_latest_github_release(repo: &str, version: GameVersion) -> Result<GitHubRelease, String> {
    let list_url = format!("https://api.github.com/repos/{repo}/releases?per_page=10");
    let client = http_client(20)?;
    if let Ok(resp) = client
        .get(&list_url)
        .header("Accept", "application/vnd.github+json")
        .send()
    {
        if resp.status().is_success() {
            if let Ok(releases) = resp.json::<Vec<GitHubRelease>>() {
                if let Some(matched) = releases
                    .into_iter()
                    .find(|rel| select_release_asset(rel, version).is_some())
                {
                    return Ok(matched);
                }
            }
        }
    }

    let api_url = format!("https://api.github.com/repos/{repo}/releases/latest");
    let resp = client
        .get(&api_url)
        .header("Accept", "application/vnd.github+json")
        .send()
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("GitHub API HTTP {}", resp.status()));
    }
    resp.json::<GitHubRelease>().map_err(|e| e.to_string())
}

fn select_release_asset(release: &GitHubRelease, version: GameVersion) -> Option<&GitHubAsset> {
    let mc_ver = version.mc_version();
    let suffix = format!("-mc{mc_ver}.jar").to_ascii_lowercase();
    if let Some(asset) = release.assets.iter().find(|asset| {
        let name = asset.name.to_ascii_lowercase();
        (name.starts_with("offline-") || name.starts_with("catalyst-") || name.starts_with("evaware-"))
            && name.ends_with(&suffix)
    }) {
        return Some(asset);
    }

    if version == GameVersion::V1_21_11 {
        return release.assets.iter().find(|asset| {
            let name = asset.name.to_ascii_lowercase();
            (name.starts_with("offline-") || name.starts_with("catalyst-") || name.starts_with("evaware-"))
                && name.ends_with(".jar")
                && !name.ends_with("-sources.jar")
                && !name.ends_with("-dev.jar")
                && !name.contains("-mc")
        });
    }

    None
}

pub fn prepare_and_launch<F>(
    version: GameVersion,
    source: &str,
    installed_tag: &str,
    username: &str,
    ram_mb: u32,
    is_ru: bool,
    mut on_progress: F,
) -> Result<Option<String>, String>
where
    F: FnMut(String, f32) + Send,
{
    let mc_ver = version.mc_version();
    let fab_ver = version.fabric_loader_version();
    let min_java = version.min_java_major();
    let game_dir = catalyst_dir(version);
    let mods_path = mods_dir(version);
    fs::create_dir_all(&mods_path).map_err(|e| e.to_string())?;

    let mut applied_tag: Option<String> = None;

    // 1. Update / install Catalyst mod (GitHub release, URL, or local dev jar)
    if let Some(repo) = parse_github_repo(source) {
        on_progress(
            tr(is_ru, "Проверка релиза Offline на GitHub...", "Checking Offline GitHub release..."),
            0.04,
        );
        let release = fetch_latest_github_release(&repo, version)?;
        let already_current =
            mods::is_catalyst_mod_installed(&mods_path) && installed_tag == release.tag_name;
        if already_current {
            applied_tag = Some(release.tag_name);
        } else if let Some(asset) = select_release_asset(&release, version) {
            download_client_package(version, &asset.browser_download_url, is_ru, &mut on_progress)?;
            applied_tag = Some(release.tag_name);
        } else {
            return Err(format!(
                "{} {mc_ver}",
                tr(
                    is_ru,
                    "В релизах GitHub нет сборки Offline для Minecraft",
                    "No Offline build found on GitHub releases for Minecraft",
                )
            ));
        }
    } else if !source.trim().is_empty() {
        download_client_package(version, source.trim(), is_ru, &mut on_progress)?;
    } else if !mods::is_catalyst_mod_installed(&mods_path) {
        if let Some(local_jar) = mods::find_local_dev_mod_jar(mc_ver) {
            on_progress(
                tr(is_ru, "Копирование локальной сборки Offline...", "Copying local Offline build..."),
                0.08,
            );
            mods::import_local_jar(&local_jar, &mods_path)?;
        }
    }

    // 2. Ensure Fabric API is installed in mods/
    if !mods::has_fabric_api(&mods_path) {
        on_progress(
            format!(
                "{} {mc_ver}...",
                tr(is_ru, "Загрузка Fabric API для", "Downloading Fabric API for")
            ),
            0.12,
        );
        mods::ensure_fabric_api_installed(mc_ver, &mods_path)?;
    }

    // 3. Ensure required Java runtime is present (local or Adoptium Temurin)
    on_progress(
        format!(
            "{} Java {min_java}...",
            tr(is_ru, "Поиск", "Checking")
        ),
        0.16,
    );
    let (javaw_exe, java_major) = ensure_java(&game_dir, min_java, is_ru, &mut on_progress)?;

    // 4. Download Minecraft metadata & client.jar
    on_progress(
        format!(
            "{} Minecraft {mc_ver}...",
            tr(is_ru, "Загрузка манифеста", "Fetching manifest for")
        ),
        0.24,
    );
    let client = http_client(60)?;
    let vanilla_json = fetch_or_load_vanilla_json(&client, &game_dir, mc_ver)?;
    let version_dir = game_dir.join("versions").join(mc_ver);
    let client_jar = version_dir.join(format!("{mc_ver}.jar"));
    if !file_matches_size(&client_jar, vanilla_json.downloads.client.size) {
        let official_jar = official_minecraft_dir()
            .join("versions")
            .join(mc_ver)
            .join(format!("{mc_ver}.jar"));
        if file_matches_size(&official_jar, vanilla_json.downloads.client.size) {
            on_progress(
                tr(is_ru, "Копирование client.jar Minecraft...", "Copying Minecraft client.jar..."),
                0.28,
            );
            fs::create_dir_all(&version_dir).map_err(|e| e.to_string())?;
            fs::copy(&official_jar, &client_jar).map_err(|e| e.to_string())?;
        } else {
            on_progress(
                format!(
                    "{} Minecraft {mc_ver} client.jar...",
                    tr(is_ru, "Скачивание", "Downloading")
                ),
                0.28,
            );
            download_to_file(&client, &vanilla_json.downloads.client.url, &client_jar)?;
        }
    }

    // 5. Fetch Fabric profile & merge libraries
    on_progress(
        format!(
            "{} Fabric {fab_ver}...",
            tr(is_ru, "Загрузка профиля", "Fetching profile")
        ),
        0.34,
    );
    let fabric_profile = fetch_or_load_fabric_profile(&client, &game_dir, mc_ver, fab_ver)?;
    let (resolved_libs, native_tasks) = collect_libraries(&vanilla_json, &fabric_profile);

    // Download libraries & extract any legacy natives
    let libs_dir = game_dir.join("libraries");
    let natives_dir = version_dir.join("natives");
    fs::create_dir_all(&natives_dir).map_err(|e| e.to_string())?;
    download_libraries_parallel(&libs_dir, &resolved_libs, is_ru, &mut on_progress)?;
    extract_native_archives(&client, &libs_dir, &natives_dir, &native_tasks)?;

    // 6. Download Minecraft assets
    on_progress(
        tr(is_ru, "Проверка индекса ресурсов Minecraft...", "Checking Minecraft asset index..."),
        0.58,
    );
    download_assets_parallel(&client, &game_dir, &vanilla_json.asset_index, is_ru, &mut on_progress)?;

    // 7. Launch Fabric + Minecraft directly via javaw.exe
    on_progress(
        tr(is_ru, "Запуск Minecraft + Offline...", "Launching Minecraft + Offline..."),
        0.96,
    );
    let mut classpath_entries: Vec<PathBuf> = resolved_libs
        .iter()
        .map(|l| libs_dir.join(&l.rel_path))
        .collect();
    classpath_entries.push(client_jar);

    spawn_minecraft(
        version,
        &javaw_exe,
        java_major,
        &game_dir,
        &natives_dir,
        &vanilla_json.asset_index.id,
        &fabric_profile.main_class,
        &classpath_entries,
        username,
        ram_mb,
        is_ru,
    )?;

    Ok(applied_tag)
}

fn tr(is_ru: bool, ru: &str, en: &str) -> String {
    if is_ru { ru.to_string() } else { en.to_string() }
}

fn file_matches_size(path: &Path, expected_size: u64) -> bool {
    if !path.is_file() {
        return false;
    }
    if expected_size == 0 {
        return path.metadata().map(|m| m.len() > 0).unwrap_or(false);
    }
    path.metadata().map(|m| m.len() == expected_size).unwrap_or(false)
}

fn download_client_package<F>(version: GameVersion, raw_url: &str, is_ru: bool, on_progress: &mut F) -> Result<(), String>
where
    F: FnMut(String, f32),
{
    on_progress(
        tr(is_ru, "Скачивание сборки Offline...", "Downloading Offline build..."),
        0.06,
    );
    let client = http_client(300)?;
    let resolved = normalize_download_url(raw_url);
    let mut resp = client.get(&resolved).send().map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("HTTP {}", resp.status()));
    }

    let is_html = resp
        .headers()
        .get(reqwest::header::CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .map(|s| s.to_ascii_lowercase().contains("text/html"))
        .unwrap_or(false);
    if is_html {
        let html = resp.text().map_err(|e| e.to_string())?;
        if let Some(confirmed) = extract_google_drive_confirm_url(&html, &resolved) {
            resp = client.get(&confirmed).send().map_err(|e| e.to_string())?;
            if !resp.status().is_success() {
                return Err(format!("HTTP {}", resp.status()));
            }
        } else {
            return Err(tr(
                is_ru,
                "Ссылка вернула HTML-страницу вместо файла",
                "URL returned HTML instead of a file",
            ));
        }
    }

    let temp_path = std::env::temp_dir().join(format!("catalyst_pkg_{}.tmp", std::process::id()));
    let mut dst = File::create(&temp_path).map_err(|e| e.to_string())?;
    let mut buf = [0u8; 65536];
    let total = resp.content_length().unwrap_or(0);
    let mut downloaded = 0u64;
    loop {
        let n = resp.read(&mut buf).map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        dst.write_all(&buf[..n]).map_err(|e| e.to_string())?;
        downloaded += n as u64;
        if total > 0 {
            let p = 0.06 + 0.05 * (downloaded as f32 / total as f32);
            on_progress(
                format!(
                    "{} ({:.1}/{:.1} MB)",
                    tr(is_ru, "Загрузка Offline...", "Downloading Offline..."),
                    downloaded as f64 / 1_048_576.0,
                    total as f64 / 1_048_576.0
                ),
                p,
            );
        }
    }
    drop(dst);

    let mods_path = mods_dir(version);
    let game_dir = catalyst_dir(version);
    fs::create_dir_all(&mods_path).map_err(|e| e.to_string())?;

    let file = File::open(&temp_path).map_err(|e| e.to_string())?;
    let mut archive = ZipArchive::new(file).map_err(|e| e.to_string())?;
    let is_mod_jar = archive.by_name("fabric.mod.json").is_ok()
        || raw_url.to_ascii_lowercase().ends_with(".jar");

    if is_mod_jar {
        mods::remove_old_catalyst_jars(&mods_path);
        fs::copy(&temp_path, mods_path.join(format!("offline-mc{}.jar", version.mc_version())))
            .map_err(|e| e.to_string())?;
    } else {
        for i in 0..archive.len() {
            let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
            let Some(rel_path) = entry.enclosed_name() else {
                continue;
            };
            let dest_path = game_dir.join(rel_path);
            if entry.is_dir() {
                fs::create_dir_all(&dest_path).map_err(|e| e.to_string())?;
            } else {
                if let Some(parent) = dest_path.parent() {
                    fs::create_dir_all(parent).map_err(|e| e.to_string())?;
                }
                let mut out = File::create(&dest_path).map_err(|e| e.to_string())?;
                std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
            }
        }
    }
    let _ = fs::remove_file(&temp_path);
    Ok(())
}

fn ensure_java<F>(game_dir: &Path, min_major: u32, is_ru: bool, on_progress: &mut F) -> Result<(PathBuf, u32), String>
where
    F: FnMut(String, f32),
{
    if let Some((path, ver)) = find_installed_java(game_dir, min_major) {
        return Ok((path, ver));
    }

    let api_url = if min_major >= 25 { ADOPTIUM_JRE25_API } else { ADOPTIUM_JRE21_API };
    let jre_folder = format!("jre{min_major}");

    on_progress(
        format!(
            "{} Java {min_major} (Adoptium JRE)...",
            tr(is_ru, "Скачивание", "Downloading")
        ),
        0.18,
    );
    let client = http_client(600)?;
    let assets: Vec<AdoptiumAsset> = client
        .get(api_url)
        .send()
        .and_then(|r| r.error_for_status())
        .and_then(|r| r.json())
        .map_err(|e| format!("Adoptium API error: {e}"))?;
    let pkg_url = assets
        .first()
        .map(|a| a.binary.package.link.clone())
        .ok_or_else(|| format!("No Java {min_major} JRE release found"))?;

    let temp_zip = std::env::temp_dir().join(format!("catalyst_{jre_folder}.zip"));
    let mut resp = client.get(&pkg_url).send().map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("JRE download HTTP {}", resp.status()));
    }
    let total = resp.content_length().unwrap_or(0);
    let mut dst = File::create(&temp_zip).map_err(|e| e.to_string())?;
    let mut buf = [0u8; 65536];
    let mut dl = 0u64;
    loop {
        let n = resp.read(&mut buf).map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        dst.write_all(&buf[..n]).map_err(|e| e.to_string())?;
        dl += n as u64;
        if total > 0 {
            let p = 0.18 + 0.05 * (dl as f32 / total as f32);
            on_progress(
                format!(
                    "{} Java {min_major}... ({:.1}/{:.1} MB)",
                    tr(is_ru, "Загрузка", "Downloading"),
                    dl as f64 / 1_048_576.0,
                    total as f64 / 1_048_576.0
                ),
                p,
            );
        }
    }
    drop(dst);

    on_progress(
        format!("{} Java {min_major}...", tr(is_ru, "Распаковка", "Extracting")),
        0.23,
    );
    let jre_root = game_dir.join("runtime").join(&jre_folder);
    let _ = fs::remove_dir_all(&jre_root);
    fs::create_dir_all(&jre_root).map_err(|e| e.to_string())?;
    let zip_file = File::open(&temp_zip).map_err(|e| e.to_string())?;
    let mut archive = ZipArchive::new(zip_file).map_err(|e| e.to_string())?;
    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
        let Some(rel_path) = entry.enclosed_name() else {
            continue;
        };
        let out_path = jre_root.join(rel_path);
        if entry.is_dir() {
            fs::create_dir_all(&out_path).map_err(|e| e.to_string())?;
        } else {
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent).map_err(|e| e.to_string())?;
            }
            let mut out = File::create(&out_path).map_err(|e| e.to_string())?;
            std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
        }
    }
    let _ = fs::remove_file(&temp_zip);

    find_installed_java(game_dir, min_major)
        .ok_or_else(|| format!("Failed to locate javaw.exe inside downloaded JRE {min_major}"))
}

fn find_installed_java(game_dir: &Path, min_major: u32) -> Option<(PathBuf, u32)> {
    let mut candidates = Vec::new();
    let jre_root = game_dir.join("runtime").join(format!("jre{min_major}"));
    collect_javaw_in_dir(&jre_root, &mut candidates);

    if let Ok(jh) = std::env::var("JAVA_HOME") {
        candidates.push(PathBuf::from(jh).join("bin").join("javaw.exe"));
    }
    for env_key in ["ProgramFiles", "ProgramFiles(x86)"] {
        if let Ok(pf) = std::env::var(env_key) {
            for sub in ["Eclipse Adoptium", "Java", "Microsoft", "Zulu", "BellSoft"] {
                collect_javaw_in_dir(&Path::new(&pf).join(sub), &mut candidates);
            }
        }
    }
    if let Ok(local) = std::env::var("LOCALAPPDATA") {
        let mc_rt = Path::new(&local)
            .join(r"Packages\Microsoft.4297127D64EC6_8wekyb3d8bbwe\LocalCache\Local\runtime");
        collect_javaw_recursive(&mc_rt, 0, 4, &mut candidates);
    }

    for cand in candidates {
        if let Some(major) = probe_java_major(&cand) {
            if major >= min_major {
                return Some((cand, major));
            }
        }
    }
    None
}

fn collect_javaw_in_dir(dir: &Path, out: &mut Vec<PathBuf>) {
    let direct = dir.join("bin").join("javaw.exe");
    if direct.is_file() {
        out.push(direct);
    }
    if let Ok(entries) = fs::read_dir(dir) {
        for entry in entries.flatten() {
            let sub = entry.path().join("bin").join("javaw.exe");
            if sub.is_file() {
                out.push(sub);
            }
        }
    }
}

fn collect_javaw_recursive(dir: &Path, depth: u8, max_depth: u8, out: &mut Vec<PathBuf>) {
    if depth > max_depth || !dir.is_dir() {
        return;
    }
    let bin_javaw = dir.join("bin").join("javaw.exe");
    if bin_javaw.is_file() {
        out.push(bin_javaw);
        return;
    }
    if let Ok(entries) = fs::read_dir(dir) {
        for entry in entries.flatten() {
            if entry.path().is_dir() {
                collect_javaw_recursive(&entry.path(), depth + 1, max_depth, out);
            }
        }
    }
}

fn probe_java_major(javaw: &Path) -> Option<u32> {
    if !javaw.is_file() {
        return None;
    }
    let java_exe = javaw.with_file_name("java.exe");
    let runner = if java_exe.is_file() { java_exe } else { javaw.to_path_buf() };
    let output = Command::new(runner)
        .arg("-version")
        .creation_flags(CREATE_NO_WINDOW)
        .output()
        .ok()?;
    let combined = format!(
        "{}\n{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    );
    let re = Regex::new(r#"version\s+"(\d+)"#).ok()?;
    let caps = re.captures(&combined)?;
    caps.get(1)?.as_str().parse::<u32>().ok()
}

fn fetch_or_load_vanilla_json(client: &Client, game_dir: &Path, mc_version: &str) -> Result<VanillaVersionJson, String> {
    let version_dir = game_dir.join("versions").join(mc_version);
    let json_path = version_dir.join(format!("{mc_version}.json"));
    if json_path.is_file() {
        if let Ok(txt) = fs::read_to_string(&json_path) {
            if let Ok(parsed) = serde_json::from_str::<VanillaVersionJson>(&txt) {
                return Ok(parsed);
            }
        }
    }

    let manifest: VersionManifestV2 = client
        .get(VERSION_MANIFEST_URL)
        .send()
        .and_then(|r| r.error_for_status())
        .and_then(|r| r.json())
        .map_err(|e| format!("Mojang manifest error: {e}"))?;
    let entry = manifest
        .versions
        .into_iter()
        .find(|v| v.id == mc_version)
        .ok_or_else(|| format!("Minecraft {mc_version} not found in Mojang manifest"))?;

    let text = client
        .get(&entry.url)
        .send()
        .and_then(|r| r.error_for_status())
        .and_then(|r| r.text())
        .map_err(|e| e.to_string())?;
    fs::create_dir_all(&version_dir).map_err(|e| e.to_string())?;
    fs::write(&json_path, &text).map_err(|e| e.to_string())?;
    serde_json::from_str::<VanillaVersionJson>(&text).map_err(|e| e.to_string())
}

fn fetch_or_load_fabric_profile(client: &Client, game_dir: &Path, mc_version: &str, fabric_loader_version: &str) -> Result<FabricProfileJson, String> {
    let ver_id = format!("fabric-loader-{fabric_loader_version}-{mc_version}");
    let ver_dir = game_dir.join("versions").join(&ver_id);
    let json_path = ver_dir.join(format!("{ver_id}.json"));
    if json_path.is_file() {
        if let Ok(txt) = fs::read_to_string(&json_path) {
            if let Ok(parsed) = serde_json::from_str::<FabricProfileJson>(&txt) {
                return Ok(parsed);
            }
        }
    }

    let url = format!(
        "https://meta.fabricmc.net/v2/versions/loader/{mc_version}/{fabric_loader_version}/profile/json"
    );
    let text = client
        .get(&url)
        .send()
        .and_then(|r| r.error_for_status())
        .and_then(|r| r.text())
        .map_err(|e| format!("Fabric Meta error: {e}"))?;
    fs::create_dir_all(&ver_dir).map_err(|e| e.to_string())?;
    fs::write(&json_path, &text).map_err(|e| e.to_string())?;
    serde_json::from_str::<FabricProfileJson>(&text).map_err(|e| e.to_string())
}

fn rules_allow_windows(rules: &[RuleEntry]) -> bool {
    if rules.is_empty() {
        return true;
    }
    let mut allowed = false;
    for rule in rules {
        let os_match = match &rule.os {
            None => true,
            Some(os) => {
                let name_ok = os.name.as_deref().map(|n| n == "windows").unwrap_or(true);
                let arch_ok = os.arch.as_deref().map(|a| a != "x86").unwrap_or(true);
                name_ok && arch_ok
            }
        };
        if os_match {
            allowed = rule.action == "allow";
        }
    }
    allowed
}

fn maven_coord_to_rel_path(coord: &str) -> Option<(String, String)> {
    let parts: Vec<&str> = coord.split(':').collect();
    if parts.len() < 3 {
        return None;
    }
    let group_path = parts[0].replace('.', "/");
    let artifact = parts[1];
    let version = parts[2];
    let classifier = parts.get(3).copied().unwrap_or("");
    let file_name = if classifier.is_empty() {
        format!("{artifact}-{version}.jar")
    } else {
        format!("{artifact}-{version}-{classifier}.jar")
    };
    let key = format!("{}:{}:{}", parts[0], artifact, classifier);
    let rel_path = format!("{group_path}/{artifact}/{version}/{file_name}");
    Some((key, rel_path))
}

fn collect_libraries(
    vanilla: &VanillaVersionJson,
    fabric: &FabricProfileJson,
) -> (Vec<ResolvedLib>, Vec<NativeArchiveTask>) {
    let mut libs: Vec<ResolvedLib> = Vec::new();
    let mut index_by_key: HashMap<String, usize> = HashMap::new();
    let mut natives: Vec<NativeArchiveTask> = Vec::new();

    for lib in &vanilla.libraries {
        if !rules_allow_windows(&lib.rules) {
            continue;
        }
        let Some(dl) = &lib.downloads else {
            continue;
        };
        if let Some(art) = &dl.artifact {
            let (key, default_rel) = maven_coord_to_rel_path(&lib.name)
                .unwrap_or_else(|| (lib.name.clone(), art.path.clone().unwrap_or_default()));
            let rel_path = art.path.clone().unwrap_or(default_rel);
            if !rel_path.is_empty() {
                if let Some(&idx) = index_by_key.get(&key) {
                    libs[idx] = ResolvedLib {
                        rel_path,
                        url: art.url.clone(),
                        size: art.size,
                    };
                } else {
                    index_by_key.insert(key.clone(), libs.len());
                    libs.push(ResolvedLib {
                        rel_path,
                        url: art.url.clone(),
                        size: art.size,
                    });
                }
            }
        }
        if let Some(nat) = dl.classifiers.get("natives-windows") {
            let rel_path = nat.path.clone().unwrap_or_default();
            if !rel_path.is_empty() {
                natives.push(NativeArchiveTask {
                    rel_path,
                    url: nat.url.clone(),
                    size: nat.size,
                });
            }
        }
    }

    // Fabric Loader libraries win over older duplicates cleanly
    for flib in &fabric.libraries {
        let Some((key, rel_path)) = maven_coord_to_rel_path(&flib.name) else {
            continue;
        };
        let base_url = flib
            .url
            .as_deref()
            .unwrap_or("https://maven.fabricmc.net/")
            .trim_end_matches('/');
        let url = format!("{base_url}/{rel_path}");
        let entry = ResolvedLib {
            rel_path,
            url,
            size: 0,
        };
        if let Some(&idx) = index_by_key.get(&key) {
            libs[idx] = entry;
        } else {
            index_by_key.insert(key, libs.len());
            libs.push(entry);
        }
    }

    (libs, natives)
}

fn download_libraries_parallel<F>(
    libs_dir: &Path,
    libs: &[ResolvedLib],
    is_ru: bool,
    on_progress: &mut F,
) -> Result<(), String>
where
    F: FnMut(String, f32),
{
    let official_libs = official_minecraft_dir().join("libraries");
    let mut missing = Vec::new();
    for lib in libs {
        let dest = libs_dir.join(&lib.rel_path);
        if file_matches_size(&dest, lib.size) {
            continue;
        }
        let seed = official_libs.join(&lib.rel_path);
        if file_matches_size(&seed, lib.size) {
            if let Some(p) = dest.parent() {
                let _ = fs::create_dir_all(p);
            }
            if fs::copy(&seed, &dest).is_ok() {
                continue;
            }
        }
        missing.push(lib.clone());
    }

    if missing.is_empty() {
        return Ok(());
    }

    let total = missing.len();
    let done = Arc::new(AtomicUsize::new(0));
    let queue = Arc::new(Mutex::new(missing));
    let first_err: Arc<Mutex<Option<String>>> = Arc::new(Mutex::new(None));

    let workers = 8usize.min(total);
    let mut handles = Vec::new();
    for _ in 0..workers {
        let q = Arc::clone(&queue);
        let d = Arc::clone(&done);
        let err_ref = Arc::clone(&first_err);
        let base = libs_dir.to_path_buf();
        handles.push(thread::spawn(move || {
            let Ok(client) = http_client(60) else {
                return;
            };
            loop {
                if err_ref.lock().unwrap().is_some() {
                    break;
                }
                let next = q.lock().unwrap().pop();
                let Some(item) = next else {
                    break;
                };
                let dest = base.join(&item.rel_path);
                if let Err(e) = download_to_file(&client, &item.url, &dest) {
                    let mut guard = err_ref.lock().unwrap();
                    if guard.is_none() {
                        *guard = Some(e);
                    }
                    break;
                }
                d.fetch_add(1, Ordering::Relaxed);
            }
        }));
    }

    while done.load(Ordering::Relaxed) < total && first_err.lock().unwrap().is_none() {
        if handles.iter().all(|h| h.is_finished()) {
            break;
        }
        let cur = done.load(Ordering::Relaxed);
        let p = 0.36 + 0.20 * (cur as f32 / total as f32);
        on_progress(
            format!(
                "{} ({cur}/{total})",
                tr(is_ru, "Загрузка библиотек", "Downloading libraries")
            ),
            p,
        );
        thread::sleep(Duration::from_millis(80));
    }

    for h in handles {
        let _ = h.join();
    }
    if let Some(e) = first_err.lock().unwrap().take() {
        return Err(e);
    }
    Ok(())
}

fn extract_native_archives(
    client: &Client,
    libs_dir: &Path,
    natives_dir: &Path,
    tasks: &[NativeArchiveTask],
) -> Result<(), String> {
    for task in tasks {
        let dest = libs_dir.join(&task.rel_path);
        if !file_matches_size(&dest, task.size) {
            download_to_file(client, &task.url, &dest)?;
        }
        let file = File::open(&dest).map_err(|e| e.to_string())?;
        let mut archive = ZipArchive::new(file).map_err(|e| e.to_string())?;
        for i in 0..archive.len() {
            let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
            let Some(rel) = entry.enclosed_name() else {
                continue;
            };
            if rel.starts_with("META-INF") || entry.is_dir() {
                continue;
            }
            let out_path = natives_dir.join(rel);
            if out_path.exists() {
                continue;
            }
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent).map_err(|e| e.to_string())?;
            }
            let mut out = File::create(&out_path).map_err(|e| e.to_string())?;
            std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

fn download_assets_parallel<F>(
    client: &Client,
    game_dir: &Path,
    asset_info: &AssetIndexInfo,
    is_ru: bool,
    on_progress: &mut F,
) -> Result<(), String>
where
    F: FnMut(String, f32),
{
    let assets_dir = game_dir.join("assets");
    let indexes_dir = assets_dir.join("indexes");
    let objects_dir = assets_dir.join("objects");
    fs::create_dir_all(&indexes_dir).map_err(|e| e.to_string())?;
    fs::create_dir_all(&objects_dir).map_err(|e| e.to_string())?;

    let index_file = indexes_dir.join(format!("{}.json", asset_info.id));
    if !index_file.is_file() {
        download_to_file(client, &asset_info.url, &index_file)?;
    }

    let raw = fs::read_to_string(&index_file).map_err(|e| e.to_string())?;
    let parsed: AssetIndexJson = serde_json::from_str(&raw).map_err(|e| e.to_string())?;

    let official_objects = official_minecraft_dir().join("assets").join("objects");
    let mut seen_hashes = HashSet::new();
    let mut missing: Vec<AssetObject> = Vec::new();

    for obj in parsed.objects.into_values() {
        if obj.hash.len() < 2 || !seen_hashes.insert(obj.hash.clone()) {
            continue;
        }
        let prefix = &obj.hash[..2];
        let dest = objects_dir.join(prefix).join(&obj.hash);
        if file_matches_size(&dest, obj.size) {
            continue;
        }
        let seed = official_objects.join(prefix).join(&obj.hash);
        if file_matches_size(&seed, obj.size) {
            if let Some(p) = dest.parent() {
                let _ = fs::create_dir_all(p);
            }
            if fs::copy(&seed, &dest).is_ok() {
                continue;
            }
        }
        missing.push(obj);
    }

    if missing.is_empty() {
        return Ok(());
    }

    let total = missing.len();
    let done = Arc::new(AtomicUsize::new(0));
    let queue = Arc::new(Mutex::new(missing));
    let first_err: Arc<Mutex<Option<String>>> = Arc::new(Mutex::new(None));

    let workers = 12usize.min(total);
    let mut handles = Vec::new();
    for _ in 0..workers {
        let q = Arc::clone(&queue);
        let d = Arc::clone(&done);
        let err_ref = Arc::clone(&first_err);
        let base = objects_dir.clone();
        handles.push(thread::spawn(move || {
            let Ok(dl_client) = http_client(60) else {
                return;
            };
            loop {
                if err_ref.lock().unwrap().is_some() {
                    break;
                }
                let next = q.lock().unwrap().pop();
                let Some(obj) = next else {
                    break;
                };
                let prefix = &obj.hash[..2];
                let dest = base.join(prefix).join(&obj.hash);
                let url = format!("https://resources.download.minecraft.net/{prefix}/{}", obj.hash);
                if let Err(e) = download_to_file(&dl_client, &url, &dest) {
                    let mut guard = err_ref.lock().unwrap();
                    if guard.is_none() {
                        *guard = Some(e);
                    }
                    break;
                }
                d.fetch_add(1, Ordering::Relaxed);
            }
        }));
    }

    while done.load(Ordering::Relaxed) < total && first_err.lock().unwrap().is_none() {
        if handles.iter().all(|h| h.is_finished()) {
            break;
        }
        let cur = done.load(Ordering::Relaxed);
        let p = 0.60 + 0.34 * (cur as f32 / total as f32);
        on_progress(
            format!(
                "{} ({cur}/{total})",
                tr(is_ru, "Загрузка ресурсов игры", "Downloading game assets")
            ),
            p,
        );
        thread::sleep(Duration::from_millis(80));
    }

    for h in handles {
        let _ = h.join();
    }
    if let Some(e) = first_err.lock().unwrap().take() {
        return Err(e);
    }
    Ok(())
}

#[allow(clippy::too_many_arguments)]
fn spawn_minecraft(
    version: GameVersion,
    javaw: &Path,
    java_major: u32,
    game_dir: &Path,
    natives_dir: &Path,
    asset_index_id: &str,
    main_class: &str,
    classpath_entries: &[PathBuf],
    username: &str,
    ram_mb: u32,
    is_ru: bool,
) -> Result<(), String> {
    let clean_nick = if username.trim().is_empty() {
        "CatalystUser".to_string()
    } else {
        username.trim().chars().take(16).collect()
    };
    let uuid = offline_uuid(&clean_nick);
    let version_name = format!(
        "fabric-loader-{}-{}",
        version.fabric_loader_version(),
        version.mc_version()
    );

    let natives_fwd = natives_dir.to_string_lossy().replace('\\', "/");
    let cp_joined: Vec<String> = classpath_entries
        .iter()
        .map(|p| p.to_string_lossy().replace('\\', "/"))
        .collect();
    let cp_str = cp_joined.join(";");

    let mut jvm_lines = vec![
        format!("-Xmx{}M", ram_mb.clamp(1024, 32768)),
        "-XX:+UnlockDiagnosticVMOptions".to_string(),
        "-XX:-UseBASE64Intrinsics".to_string(),
        "--enable-native-access=ALL-UNNAMED".to_string(),
        "-Djoml.nounsafe=true".to_string(),
        format!("\"-Djava.library.path={natives_fwd}\""),
        format!("\"-Djna.tmpdir={natives_fwd}\""),
        format!("\"-Dorg.lwjgl.system.SharedLibraryExtractPath={natives_fwd}\""),
        format!("\"-Dio.netty.native.workdir={natives_fwd}\""),
        "-Dminecraft.launcher.brand=Offline".to_string(),
        "-Dminecraft.launcher.version=1.0.0".to_string(),
        "\"-DFabricMcEmu= net.minecraft.client.main.Main \"".to_string(),
    ];
    if java_major >= 23 {
        jvm_lines.push("--sun-misc-unsafe-memory-access=allow".to_string());
    }
    jvm_lines.push("-cp".to_string());
    jvm_lines.push(format!("\"{cp_str}\""));

    let argfile = game_dir.join("launch_jvm.argfile");
    fs::write(&argfile, jvm_lines.join("\n")).map_err(|e| e.to_string())?;

    let logs_dir = game_dir.join("logs");
    fs::create_dir_all(&logs_dir).map_err(|e| e.to_string())?;
    let launch_log_path = logs_dir.join("loader_launch.log");
    let stdout_file = File::create(&launch_log_path).map_err(|e| e.to_string())?;
    let stderr_file = stdout_file.try_clone().map_err(|e| e.to_string())?;

    let assets_dir = game_dir.join("assets");
    let mut child = Command::new(javaw)
        .current_dir(game_dir)
        .arg(format!("@{}", argfile.display()))
        .arg(main_class)
        .args([
            "--username",
            &clean_nick,
            "--version",
            &version_name,
            "--gameDir",
            &game_dir.to_string_lossy(),
            "--assetsDir",
            &assets_dir.to_string_lossy(),
            "--assetIndex",
            asset_index_id,
            "--uuid",
            &uuid,
            "--accessToken",
            "0",
            "--userType",
            "legacy",
            "--versionType",
            "release",
        ])
        .stdout(Stdio::from(stdout_file))
        .stderr(Stdio::from(stderr_file))
        .spawn()
        .map_err(|e| format!("Failed to start Java: {e}"))?;

    thread::sleep(Duration::from_millis(1200));
    if let Ok(Some(status)) = child.try_wait() {
        let log_tail = fs::read_to_string(&launch_log_path).unwrap_or_default();
        let last_lines: Vec<&str> = log_tail.lines().rev().take(4).collect();
        let hint = last_lines.into_iter().rev().collect::<Vec<_>>().join(" | ");
        return Err(format!(
            "{} ({status}): {hint}",
            tr(
                is_ru,
                "Minecraft завершился сразу после запуска",
                "Minecraft exited immediately after launch"
            )
        ));
    }

    Ok(())
}

// Offline Mojang v3 UUID: MD5("OfflinePlayer:" + username) with version=3 & RFC 4122 variant
fn offline_uuid(username: &str) -> String {
    let mut hash = md5(format!("OfflinePlayer:{username}").as_bytes());
    hash[6] = (hash[6] & 0x0F) | 0x30;
    hash[8] = (hash[8] & 0x3F) | 0x80;
    format!(
        "{:02x}{:02x}{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}{:02x}{:02x}{:02x}{:02x}",
        hash[0], hash[1], hash[2], hash[3], hash[4], hash[5], hash[6], hash[7],
        hash[8], hash[9], hash[10], hash[11], hash[12], hash[13], hash[14], hash[15]
    )
}

fn md5(data: &[u8]) -> [u8; 16] {
    const S: [u32; 64] = [
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    ];
    const K: [u32; 64] = [
        0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613, 0xfd469501,
        0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193, 0xa679438e, 0x49b40821,
        0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d, 0x02441453, 0xd8a1e681, 0xe7d3fbc8,
        0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed, 0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a,
        0xfffa3942, 0x8771f681, 0x6d9d6122, 0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70,
        0x289b7ec6, 0xeaa127fa, 0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665,
        0xf4292244, 0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
        0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb, 0xeb86d391,
    ];
    let mut msg = data.to_vec();
    let bit_len = (data.len() as u64).wrapping_mul(8);
    msg.push(0x80);
    while (msg.len() % 64) != 56 {
        msg.push(0);
    }
    msg.extend_from_slice(&bit_len.to_le_bytes());

    let (mut a0, mut b0, mut c0, mut d0) = (0x6745_2301u32, 0xefcd_ab89u32, 0x98ba_dcfeu32, 0x1032_5476u32);
    for chunk in msg.chunks_exact(64) {
        let mut m = [0u32; 16];
        for (i, w) in m.iter_mut().enumerate() {
            *w = u32::from_le_bytes([chunk[i * 4], chunk[i * 4 + 1], chunk[i * 4 + 2], chunk[i * 4 + 3]]);
        }
        let (mut a, mut b, mut c, mut d) = (a0, b0, c0, d0);
        for i in 0..64 {
            let (f, g) = match i {
                0..=15 => ((b & c) | ((!b) & d), i),
                16..=31 => ((d & b) | ((!d) & c), (5 * i + 1) % 16),
                32..=47 => (b ^ c ^ d, (3 * i + 5) % 16),
                _ => (c ^ (b | (!d)), (7 * i) % 16),
            };
            let temp = d;
            d = c;
            c = b;
            b = b.wrapping_add(a.wrapping_add(f).wrapping_add(K[i]).wrapping_add(m[g]).rotate_left(S[i]));
            a = temp;
        }
        a0 = a0.wrapping_add(a);
        b0 = b0.wrapping_add(b);
        c0 = c0.wrapping_add(c);
        d0 = d0.wrapping_add(d);
    }
    let mut out = [0u8; 16];
    out[0..4].copy_from_slice(&a0.to_le_bytes());
    out[4..8].copy_from_slice(&b0.to_le_bytes());
    out[8..12].copy_from_slice(&c0.to_le_bytes());
    out[12..16].copy_from_slice(&d0.to_le_bytes());
    out
}
