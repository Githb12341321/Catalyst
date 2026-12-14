use regex::Regex;
use reqwest::blocking::Client;
use serde::Deserialize;
use std::collections::HashSet;
use std::ffi::c_void;
use std::fs::{self, File};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::time::Duration;
use zip::ZipArchive;

pub const FABRIC_API_MODRINTH_ID: &str = "P7dR8mSH";

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum GameVersion {
    V1_21_11,
    V26_3,
}

impl GameVersion {
    pub const ALL: [GameVersion; 2] = [GameVersion::V1_21_11, GameVersion::V26_3];

    pub fn from_str_or_default(s: &str) -> Self {
        match s.trim() {
            "1.21.11" => GameVersion::V1_21_11,
            _ => GameVersion::V26_3,
        }
    }

    pub fn mc_version(self) -> &'static str {
        match self {
            GameVersion::V1_21_11 => "1.21.11",
            GameVersion::V26_3 => "26.3",
        }
    }

    pub fn fabric_loader_version(self) -> &'static str {
        match self {
            GameVersion::V1_21_11 => "0.19.3",
            GameVersion::V26_3 => "0.20.1",
        }
    }

    pub fn min_java_major(self) -> u32 {
        match self {
            GameVersion::V1_21_11 => 21,
            GameVersion::V26_3 => 25,
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum ModSource {
    Modrinth,
    CurseForge,
}

#[derive(Clone)]
pub struct InstalledMod {
    pub file_name: String,
    pub display_name: String,
    pub mod_id: String,
    pub version: String,
    pub enabled: bool,
    pub is_core: bool,
    pub size_bytes: u64,
    pub path: PathBuf,
}

#[derive(Clone)]
pub struct CatalogMod {
    pub source: ModSource,
    pub id: String,
    pub title: String,
    pub author: String,
    pub description: String,
    pub downloads: u64,
    pub web_url: String,
}

#[derive(Deserialize)]
struct FabricModJson {
    id: Option<String>,
    name: Option<String>,
    version: Option<String>,
}

#[derive(Deserialize)]
struct ModrinthSearchResponse {
    #[serde(default)]
    hits: Vec<ModrinthHit>,
}

#[derive(Deserialize)]
struct ModrinthHit {
    project_id: String,
    slug: String,
    title: String,
    #[serde(default)]
    author: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    downloads: u64,
}

#[derive(Deserialize)]
struct ModrinthVersion {
    #[serde(default)]
    files: Vec<ModrinthFile>,
    #[serde(default)]
    dependencies: Vec<ModrinthDependency>,
}

#[derive(Deserialize)]
struct ModrinthFile {
    url: String,
    filename: String,
    #[serde(default)]
    primary: bool,
}

#[derive(Deserialize)]
struct ModrinthDependency {
    project_id: Option<String>,
    dependency_type: Option<String>,
}

#[derive(Deserialize)]
struct CurseForgeSearchResponse {
    #[serde(default)]
    data: Vec<CurseForgeMod>,
}

#[derive(Deserialize)]
struct CurseForgeMod {
    id: u64,
    name: String,
    #[serde(default)]
    summary: String,
    #[serde(rename = "downloadCount", default)]
    download_count: u64,
    #[serde(default)]
    authors: Vec<CurseForgeAuthor>,
    #[serde(default)]
    links: Option<CurseForgeLinks>,
}

#[derive(Deserialize)]
struct CurseForgeAuthor {
    name: String,
}

#[derive(Deserialize)]
struct CurseForgeLinks {
    #[serde(rename = "websiteUrl")]
    website_url: Option<String>,
}

#[derive(Deserialize)]
struct CurseForgeFilesResponse {
    #[serde(default)]
    data: Vec<CurseForgeFile>,
}

#[derive(Deserialize)]
struct CurseForgeFile {
    #[serde(rename = "fileName")]
    file_name: String,
    #[serde(rename = "downloadUrl")]
    download_url: Option<String>,
}

pub fn http_client(timeout_secs: u64) -> Result<Client, String> {
    Client::builder()
        .cookie_store(true)
        .timeout(Duration::from_secs(timeout_secs))
        .user_agent("CatalystLoader/1.0")
        .build()
        .map_err(|e| e.to_string())
}

pub fn url_encode_component(input: &str) -> String {
    let mut out = String::with_capacity(input.len() * 2);
    for b in input.as_bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(*b as char);
            }
            _ => out.push_str(&format!("%{:02X}", b)),
        }
    }
    out
}

pub fn scan_installed_mods(mods_dir: &Path) -> Vec<InstalledMod> {
    let mut result = Vec::new();
    let Ok(entries) = fs::read_dir(mods_dir) else {
        return result;
    };

    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_file() {
            continue;
        }
        let Some(file_name) = entry.file_name().to_str().map(str::to_string) else {
            continue;
        };
        let lower = file_name.to_ascii_lowercase();
        let enabled = if lower.ends_with(".jar") {
            true
        } else if lower.ends_with(".jar.disabled") {
            false
        } else {
            continue;
        };

        let meta = read_fabric_mod_meta(&path);
        let fallback_name = file_name
            .trim_end_matches(".disabled")
            .trim_end_matches(".jar")
            .to_string();
        let mod_id = meta.as_ref().and_then(|m| m.id.clone()).unwrap_or_default();
        let display_name = meta
            .as_ref()
            .and_then(|m| m.name.clone())
            .filter(|s| !s.trim().is_empty())
            .unwrap_or(fallback_name);
        let version = meta.and_then(|m| m.version).unwrap_or_default();

        let id_lower = mod_id.to_ascii_lowercase();
        let is_core = id_lower == "evaware"
            || id_lower == "catalyst"
            || id_lower == "fabric-api"
            || lower.contains("catalyst")
            || lower.contains("evaware")
            || lower.starts_with("fabric-api");

        let size_bytes = entry.metadata().map(|m| m.len()).unwrap_or(0);
        result.push(InstalledMod {
            file_name,
            display_name,
            mod_id,
            version,
            enabled,
            is_core,
            size_bytes,
            path,
        });
    }

    result.sort_by(|a, b| {
        b.is_core
            .cmp(&a.is_core)
            .then_with(|| b.enabled.cmp(&a.enabled))
            .then_with(|| {
                a.display_name
                    .to_ascii_lowercase()
                    .cmp(&b.display_name.to_ascii_lowercase())
            })
    });
    result
}

fn read_fabric_mod_meta(jar_path: &Path) -> Option<FabricModJson> {
    let file = File::open(jar_path).ok()?;
    let mut archive = ZipArchive::new(file).ok()?;
    let mut entry = archive.by_name("fabric.mod.json").ok()?;
    let mut text = String::new();
    entry.read_to_string(&mut text).ok()?;
    serde_json::from_str::<FabricModJson>(&text).ok()
}

pub fn is_catalyst_mod_installed(mods_dir: &Path) -> bool {
    scan_installed_mods(mods_dir).iter().any(|m| {
        let lower_file = m.file_name.to_ascii_lowercase();
        let lower_id = m.mod_id.to_ascii_lowercase();
        m.enabled
            && (lower_id == "evaware"
                || lower_id == "catalyst"
                || lower_file.contains("catalyst")
                || lower_file.contains("evaware")
                || lower_file.starts_with("offline-"))
    })
}

pub fn has_fabric_api(mods_dir: &Path) -> bool {
    scan_installed_mods(mods_dir).iter().any(|m| {
        let lower_file = m.file_name.to_ascii_lowercase();
        let lower_id = m.mod_id.to_ascii_lowercase();
        m.enabled && (lower_id == "fabric-api" || lower_file.starts_with("fabric-api"))
    })
}

pub fn toggle_mod(mod_item: &InstalledMod) -> Result<(), String> {
    let new_path = if mod_item.enabled {
        PathBuf::from(format!("{}.disabled", mod_item.path.display()))
    } else if let Some(s) = mod_item.path.to_str() {
        PathBuf::from(s.trim_end_matches(".disabled"))
    } else {
        return Err("Invalid file path".to_string());
    };
    fs::rename(&mod_item.path, &new_path).map_err(|e| e.to_string())
}

pub fn delete_mod(mod_item: &InstalledMod) -> Result<(), String> {
    fs::remove_file(&mod_item.path).map_err(|e| e.to_string())
}

pub fn import_local_jar(src: &Path, mods_dir: &Path) -> Result<String, String> {
    if !src.is_file() {
        return Err("Selected path is not a file".to_string());
    }
    let name = src
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| "Invalid filename".to_string())?;
    if !name.to_ascii_lowercase().ends_with(".jar") {
        return Err("Only .jar mod files are supported".to_string());
    }
    fs::create_dir_all(mods_dir).map_err(|e| e.to_string())?;

    let is_catalyst = read_fabric_mod_meta(src)
        .and_then(|m| m.id)
        .map(|id| id.eq_ignore_ascii_case("evaware") || id.eq_ignore_ascii_case("catalyst"))
        .unwrap_or_else(|| {
            let l = name.to_ascii_lowercase();
            l.contains("catalyst") || l.contains("evaware") || l.starts_with("offline-")
        });

    if is_catalyst {
        remove_old_catalyst_jars(mods_dir);
    }

    let dest = mods_dir.join(name);
    fs::copy(src, &dest).map_err(|e| e.to_string())?;
    Ok(name.to_string())
}

pub fn remove_old_catalyst_jars(mods_dir: &Path) {
    if let Ok(entries) = fs::read_dir(mods_dir) {
        for entry in entries.flatten() {
            let path = entry.path();
            if let Some(name) = entry.file_name().to_str() {
                let lower = name.to_ascii_lowercase();
                if (lower.ends_with(".jar") || lower.ends_with(".jar.disabled"))
                    && (lower.contains("catalyst") || lower.contains("evaware") || lower.starts_with("offline-"))
                {
                    let _ = fs::remove_file(path);
                }
            }
        }
    }
}

pub fn find_local_dev_mod_jar(mc_version: &str) -> Option<PathBuf> {
    let mut search_dirs = Vec::new();
    if let Ok(cwd) = std::env::current_dir() {
        search_dirs.push(cwd.join("build").join("libs"));
        if let Some(parent) = cwd.parent() {
            search_dirs.push(parent.join("build").join("libs"));
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        let mut cur = exe.parent().map(Path::to_path_buf);
        for _ in 0..4 {
            if let Some(dir) = cur {
                search_dirs.push(dir.clone());
                search_dirs.push(dir.join("build").join("libs"));
                cur = dir.parent().map(Path::to_path_buf);
            }
        }
    }

    let suffix = format!("-mc{mc_version}.jar").to_ascii_lowercase();
    for dir in &search_dirs {
        let Ok(entries) = fs::read_dir(dir) else {
            continue;
        };
        let mut jars: Vec<PathBuf> = entries
            .flatten()
            .map(|e| e.path())
            .filter(|p| {
                p.is_file()
                    && p.file_name()
                        .and_then(|n| n.to_str())
                        .map(|n| {
                            let l = n.to_ascii_lowercase();
                            l.ends_with(&suffix)
                                && (l.contains("evaware") || l.contains("catalyst") || l.starts_with("offline-"))
                        })
                        .unwrap_or(false)
            })
            .collect();
        jars.sort();
        if let Some(best) = jars.pop() {
            return Some(best);
        }
    }

    for dir in search_dirs {
        let Ok(entries) = fs::read_dir(dir) else {
            continue;
        };
        let mut jars: Vec<PathBuf> = entries
            .flatten()
            .map(|e| e.path())
            .filter(|p| {
                p.is_file()
                    && p.file_name()
                        .and_then(|n| n.to_str())
                        .map(|n| {
                            let l = n.to_ascii_lowercase();
                            l.ends_with(".jar")
                                && !l.ends_with("-sources.jar")
                                && !l.ends_with("-dev.jar")
                                && !l.contains("-mc")
                                && (l.contains("evaware") || l.contains("catalyst") || l.starts_with("offline-"))
                        })
                        .unwrap_or(false)
            })
            .collect();
        jars.sort();
        if let Some(best) = jars.pop() {
            return Some(best);
        }
    }
    None
}

pub fn search_modrinth(query: &str, mc_version: &str, limit: usize) -> Result<Vec<CatalogMod>, String> {
    let facets = format!(
        "[[\"versions:{mc_version}\"],[\"categories:fabric\"],[\"project_type:mod\"]]"
    );
    let url = format!(
        "https://api.modrinth.com/v2/search?query={}&facets={}&index=downloads&limit={}",
        url_encode_component(query.trim()),
        url_encode_component(&facets),
        limit
    );
    let client = http_client(20)?;
    let resp = client.get(url).send().map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Modrinth HTTP {}", resp.status()));
    }
    let parsed: ModrinthSearchResponse = resp.json().map_err(|e| e.to_string())?;
    Ok(parsed
        .hits
        .into_iter()
        .map(|h| CatalogMod {
            source: ModSource::Modrinth,
            id: h.project_id,
            title: h.title,
            author: h.author,
            description: h.description,
            downloads: h.downloads,
            web_url: format!("https://modrinth.com/mod/{}", h.slug),
        })
        .collect())
}

pub fn install_modrinth_project(
    project_id: &str,
    mc_version: &str,
    mods_dir: &Path,
    visited: &mut HashSet<String>,
) -> Result<String, String> {
    if !visited.insert(project_id.to_string()) {
        return Ok(String::new());
    }

    let url = format!(
        "https://api.modrinth.com/v2/project/{project_id}/version?game_versions={}&loaders={}",
        url_encode_component(&format!("[\"{mc_version}\"]")),
        url_encode_component("[\"fabric\"]")
    );
    let client = http_client(30)?;
    let resp = client.get(url).send().map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Modrinth API HTTP {}", resp.status()));
    }
    let versions: Vec<ModrinthVersion> = resp.json().map_err(|e| e.to_string())?;
    let ver = versions
        .into_iter()
        .next()
        .ok_or_else(|| format!("No Fabric {mc_version} file available for {project_id}"))?;

    for dep in &ver.dependencies {
        if dep.dependency_type.as_deref() == Some("required") {
            if let Some(dep_id) = &dep.project_id {
                let _ = install_modrinth_project(dep_id, mc_version, mods_dir, visited);
            }
        }
    }

    let file = ver
        .files
        .iter()
        .find(|f| f.primary && f.filename.to_ascii_lowercase().ends_with(".jar"))
        .or_else(|| {
            ver.files
                .iter()
                .find(|f| f.filename.to_ascii_lowercase().ends_with(".jar"))
        })
        .ok_or_else(|| "No .jar file in Modrinth release".to_string())?;

    fs::create_dir_all(mods_dir).map_err(|e| e.to_string())?;
    let dest = mods_dir.join(&file.filename);
    download_to_file(&client, &file.url, &dest)?;
    Ok(file.filename.clone())
}

pub fn ensure_fabric_api_installed(mc_version: &str, mods_dir: &Path) -> Result<Option<String>, String> {
    if has_fabric_api(mods_dir) {
        return Ok(None);
    }
    let mut visited = HashSet::new();
    let name = install_modrinth_project(FABRIC_API_MODRINTH_ID, mc_version, mods_dir, &mut visited)?;
    Ok(Some(name))
}

pub fn search_curseforge(query: &str, mc_version: &str, api_key: &str, limit: usize) -> Result<Vec<CatalogMod>, String> {
    let key = api_key.trim();
    if key.is_empty() {
        return Err("CURSEFORGE_KEY_REQUIRED".to_string());
    }
    let url = format!(
        "https://api.curseforge.com/v1/mods/search?gameId=432&classId=6&gameVersion={mc_version}&modLoaderType=4&sortField=2&sortOrder=desc&pageSize={limit}&searchFilter={}",
        url_encode_component(query.trim())
    );
    let client = http_client(20)?;
    let resp = client
        .get(url)
        .header("x-api-key", key)
        .header("Accept", "application/json")
        .send()
        .map_err(|e| e.to_string())?;
    if resp.status().as_u16() == 403 || resp.status().as_u16() == 401 {
        return Err("Invalid CurseForge API key (HTTP 401/403)".to_string());
    }
    if !resp.status().is_success() {
        return Err(format!("CurseForge HTTP {}", resp.status()));
    }
    let parsed: CurseForgeSearchResponse = resp.json().map_err(|e| e.to_string())?;
    Ok(parsed
        .data
        .into_iter()
        .map(|m| CatalogMod {
            source: ModSource::CurseForge,
            id: m.id.to_string(),
            title: m.name,
            author: m
                .authors
                .first()
                .map(|a| a.name.clone())
                .unwrap_or_default(),
            description: m.summary,
            downloads: m.download_count,
            web_url: m
                .links
                .and_then(|l| l.website_url)
                .unwrap_or_else(|| "https://www.curseforge.com/minecraft/mc-mods".to_string()),
        })
        .collect())
}

pub fn install_curseforge_mod(mod_id: &str, mc_version: &str, api_key: &str, mods_dir: &Path) -> Result<String, String> {
    let key = api_key.trim();
    if key.is_empty() {
        return Err("CURSEFORGE_KEY_REQUIRED".to_string());
    }
    let client = http_client(30)?;
    let url = format!(
        "https://api.curseforge.com/v1/mods/{mod_id}/files?gameVersion={mc_version}&modLoaderType=4&pageSize=10"
    );
    let resp = client
        .get(url)
        .header("x-api-key", key)
        .header("Accept", "application/json")
        .send()
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("CurseForge API HTTP {}", resp.status()));
    }
    let parsed: CurseForgeFilesResponse = resp.json().map_err(|e| e.to_string())?;
    let file = parsed
        .data
        .into_iter()
        .find(|f| f.file_name.to_ascii_lowercase().ends_with(".jar"))
        .ok_or_else(|| format!("No Fabric {mc_version} .jar file found"))?;

    let dl = file.download_url.ok_or_else(|| {
        "Author disabled third-party API downloads for this mod; download from browser and drag .jar into Mods"
            .to_string()
    })?;

    fs::create_dir_all(mods_dir).map_err(|e| e.to_string())?;
    let dest = mods_dir.join(&file.file_name);
    download_to_file(&client, &dl, &dest)?;
    Ok(file.file_name)
}

pub fn install_mod_from_url(raw_url: &str, mods_dir: &Path) -> Result<String, String> {
    let client = http_client(120)?;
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
            return Err("URL returned HTML instead of a .jar file".to_string());
        }
    }

    let guessed_name = filename_from_response_or_url(&resp, &resolved)
        .unwrap_or_else(|| format!("custom-mod-{}.jar", std::process::id()));
    let final_name = if guessed_name.to_ascii_lowercase().ends_with(".jar") {
        guessed_name
    } else {
        format!("{guessed_name}.jar")
    };

    fs::create_dir_all(mods_dir).map_err(|e| e.to_string())?;
    let dest = mods_dir.join(&final_name);
    let mut out = File::create(&dest).map_err(|e| e.to_string())?;
    let mut buf = [0u8; 65536];
    loop {
        let n = resp.read(&mut buf).map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        out.write_all(&buf[..n]).map_err(|e| e.to_string())?;
    }
    Ok(final_name)
}

fn filename_from_response_or_url(resp: &reqwest::blocking::Response, url: &str) -> Option<String> {
    if let Some(cd) = resp
        .headers()
        .get(reqwest::header::CONTENT_DISPOSITION)
        .and_then(|v| v.to_str().ok())
    {
        if let Ok(re) = Regex::new(r#"filename="?([^";]+)"?"#) {
            if let Some(c) = re.captures(cd) {
                if let Some(m) = c.get(1) {
                    let s = m.as_str().trim();
                    if !s.is_empty() {
                        return Some(s.to_string());
                    }
                }
            }
        }
    }
    let clean = url.split('?').next().unwrap_or(url);
    clean
        .rsplit('/')
        .next()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

pub fn download_to_file(client: &Client, url: &str, dest: &Path) -> Result<(), String> {
    if let Some(parent) = dest.parent() {
        fs::create_dir_all(parent).map_err(|e| e.to_string())?;
    }
    let temp = dest.with_extension("part");
    let mut resp = client.get(url).send().map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("HTTP {} downloading {}", resp.status(), url));
    }
    let mut out = File::create(&temp).map_err(|e| e.to_string())?;
    let mut buf = [0u8; 65536];
    loop {
        let n = resp.read(&mut buf).map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        out.write_all(&buf[..n]).map_err(|e| e.to_string())?;
    }
    drop(out);
    if dest.exists() {
        let _ = fs::remove_file(dest);
    }
    fs::rename(&temp, dest).map_err(|e| e.to_string())
}

pub fn normalize_download_url(url: &str) -> String {
    let trimmed = url.trim();
    let patterns = [
        r"drive\.google\.com/file/d/([a-zA-Z0-9_-]+)",
        r"drive\.google\.com/open\?id=([a-zA-Z0-9_-]+)",
        r"drive\.google\.com/uc\?.*id=([a-zA-Z0-9_-]+)",
    ];
    for pat in &patterns {
        if let Ok(re) = Regex::new(pat) {
            if let Some(caps) = re.captures(trimmed) {
                if let Some(id) = caps.get(1) {
                    return format!("https://drive.google.com/uc?export=download&id={}", id.as_str());
                }
            }
        }
    }
    trimmed.to_string()
}

pub fn extract_google_drive_confirm_url(html: &str, current_url: &str) -> Option<String> {
    let action_re = Regex::new(r#"(?i)action="([^"]*drive\.usercontent\.google\.com/download[^"]*)""#).ok()?;
    if let Some(caps) = action_re.captures(html) {
        let base_action = caps.get(1)?.as_str().replace("&amp;", "&");
        let input_re = Regex::new(r#"(?i)<input[^>]+type="hidden"[^>]+name="([^"]+)"[^>]+value="([^"]*)""#).ok()?;
        let mut params = Vec::new();
        for ic in input_re.captures_iter(html) {
            let k = ic.get(1).map(|m| m.as_str()).unwrap_or("");
            let v = ic.get(2).map(|m| m.as_str()).unwrap_or("").replace("&amp;", "&");
            params.push(format!("{k}={v}"));
        }
        let sep = if base_action.contains('?') { "&" } else { "?" };
        return Some(format!("{base_action}{sep}{}", params.join("&")));
    }

    let confirm_re = Regex::new(r"confirm=([0-9A-Za-z_]+)").ok()?;
    if let Some(caps) = confirm_re.captures(html) {
        let sep = if current_url.contains('?') { "&" } else { "?" };
        return Some(format!("{current_url}{sep}confirm={}", caps.get(1)?.as_str()));
    }
    None
}

#[repr(C)]
struct OpenFileNameW {
    l_struct_size: u32,
    hwnd_owner: *mut c_void,
    h_instance: *mut c_void,
    lpstr_filter: *const u16,
    lpstr_custom_filter: *mut u16,
    n_max_cust_filter: u32,
    n_filter_index: u32,
    lpstr_file: *mut u16,
    n_max_file: u32,
    lpstr_file_title: *mut u16,
    n_max_file_title: u32,
    lpstr_initial_dir: *const u16,
    lpstr_title: *const u16,
    flags: u32,
    n_file_offset: u16,
    n_file_extension: u16,
    lpstr_def_ext: *const u16,
    l_cust_data: usize,
    lpfn_hook: *const c_void,
    lp_template_name: *const u16,
    pv_reserved: *mut c_void,
    dw_reserved: u32,
    flags_ex: u32,
}

#[link(name = "comdlg32")]
extern "system" {
    fn GetOpenFileNameW(lpofn: *mut OpenFileNameW) -> i32;
}

pub fn pick_jar_files_native() -> Vec<PathBuf> {
    let filter: Vec<u16> = "Mod JAR (*.jar)\0*.jar\0All Files\0*.*\0\0"
        .encode_utf16()
        .collect();
    let title: Vec<u16> = "Select Fabric Mod JAR(s)\0".encode_utf16().collect();
    let mut buffer = vec![0u16; 32768];

    const OFN_ALLOWMULTISELECT: u32 = 0x0000_0200;
    const OFN_EXPLORER: u32 = 0x0008_0000;
    const OFN_FILEMUSTEXIST: u32 = 0x0000_1000;
    const OFN_NOCHANGEDIR: u32 = 0x0000_0008;

    let mut ofn = OpenFileNameW {
        l_struct_size: std::mem::size_of::<OpenFileNameW>() as u32,
        hwnd_owner: std::ptr::null_mut(),
        h_instance: std::ptr::null_mut(),
        lpstr_filter: filter.as_ptr(),
        lpstr_custom_filter: std::ptr::null_mut(),
        n_max_cust_filter: 0,
        n_filter_index: 1,
        lpstr_file: buffer.as_mut_ptr(),
        n_max_file: buffer.len() as u32,
        lpstr_file_title: std::ptr::null_mut(),
        n_max_file_title: 0,
        lpstr_initial_dir: std::ptr::null(),
        lpstr_title: title.as_ptr(),
        flags: OFN_ALLOWMULTISELECT | OFN_EXPLORER | OFN_FILEMUSTEXIST | OFN_NOCHANGEDIR,
        n_file_offset: 0,
        n_file_extension: 0,
        lpstr_def_ext: std::ptr::null(),
        l_cust_data: 0,
        lpfn_hook: std::ptr::null(),
        lp_template_name: std::ptr::null(),
        pv_reserved: std::ptr::null_mut(),
        dw_reserved: 0,
        flags_ex: 0,
    };

    let ok = unsafe { GetOpenFileNameW(&mut ofn) };
    if ok == 0 {
        return Vec::new();
    }

    let mut parts: Vec<String> = Vec::new();
    let mut start = 0;
    for i in 0..buffer.len() {
        if buffer[i] == 0 {
            if i == start {
                break;
            }
            parts.push(String::from_utf16_lossy(&buffer[start..i]));
            start = i + 1;
        }
    }

    match parts.len() {
        0 => Vec::new(),
        1 => vec![PathBuf::from(&parts[0])],
        _ => {
            let dir = Path::new(&parts[0]);
            parts[1..].iter().map(|f| dir.join(f)).collect()
        }
    }
}
