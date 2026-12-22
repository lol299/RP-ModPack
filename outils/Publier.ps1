# =====================================================================
#  Publier.ps1 - publie le modpack RP sur GitHub (pour l'admin seulement)
#  Utilisation : clic droit > "Executer avec PowerShell", ou Publier.bat
# =====================================================================
param(
    [string]$Instance = "E:\Jeux\curseforge\Instances\RP",
    [string]$Message = "",
    [switch]$SansEnvoi   # prepare tout mais n'envoie rien sur GitHub
)
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Repo = Split-Path -Parent $PSScriptRoot
$Overrides = Join-Path $Repo "overrides"
$Utf8 = New-Object System.Text.UTF8Encoding($false)

# --- Ce qui est envoye aux joueurs (en plus des mods) ---------------------
$Dossiers = @("config", "resourcepacks", "shaderpacks")
# Fichiers copies seulement s'ils n'existent pas encore chez le joueur
$PremiereFois = @("servers.dat")
# Fichiers/dossiers jamais envoyes (reglages perso de chaque joueur)
$Exclus = @(
    "config/fancymenu/user_variables.db",
    "config/embeddium-options.json",
    "config/embeddium-fingerprint.json",
    "config/jei/world/*",
    "*.bak", "*.bak.*", "*.backup"
)

function Test-Exclu([string]$rel) {
    foreach ($e in $Exclus) { if ($rel -like $e) { return $true } }
    return $false
}
function Get-Sha1([string]$path) { (Get-FileHash -Algorithm SHA1 -LiteralPath $path).Hash.ToLower() }

Write-Host "=== Publication du modpack ===" -ForegroundColor Cyan
if (-not (Test-Path (Join-Path $Instance "mods"))) { throw "Dossier mods introuvable dans $Instance" }

# --- 1. Mods : trouver un lien de telechargement pour chaque .jar ---------
Write-Host "Analyse des mods..."
$jars = Get-ChildItem -LiteralPath (Join-Path $Instance "mods") -Filter *.jar | Sort-Object Name
$hash = @{}
foreach ($j in $jars) { $hash[$j.Name] = Get-Sha1 $j.FullName }

# Modrinth (recherche par empreinte exacte du fichier)
$body = @{ hashes = @($hash.Values); algorithm = "sha1" } | ConvertTo-Json
$mr = Invoke-RestMethod -Method Post -Uri "https://api.modrinth.com/v2/version_files" -Body $body `
      -ContentType "application/json" -UserAgent "rp-modpack-updater/1.0"
$mrUrl = @{}
foreach ($p in $mr.PSObject.Properties) {
    foreach ($f in $p.Value.files) { if ($f.hashes.sha1 -eq $p.Name) { $mrUrl[$p.Name] = $f.url } }
}
# CurseForge (liens connus par l'appli CurseForge)
$cfUrl = @{}
$ci = Join-Path $Instance "minecraftinstance.json"
if (Test-Path $ci) {
    $inst = [IO.File]::ReadAllText($ci) | ConvertFrom-Json
    foreach ($a in $inst.installedAddons) {
        $f = $a.installedFile
        if ($f -and $f.downloadUrl) { $cfUrl[$f.fileNameOnDisk] = $f.downloadUrl }
    }
}
# Mods maison : le .jar est dans le dossier mods-maison du depot, telecharge depuis GitHub
$maison = Join-Path $Repo "mods-maison"
$mods = @(); $introuvables = @()
foreach ($j in $jars) {
    $h = $hash[$j.Name]
    $url = $null
    $local = Join-Path $maison $j.Name
    if ((Test-Path -LiteralPath $local) -and ((Get-Sha1 $local) -eq $h)) {
        $url = "https://raw.githubusercontent.com/lol299/RP-ModPack/main/mods-maison/" + [Uri]::EscapeDataString($j.Name)
    }
    elseif ($mrUrl.ContainsKey($h)) { $url = $mrUrl[$h] }
    elseif ($cfUrl.ContainsKey($j.Name)) { $url = $cfUrl[$j.Name] }
    if (-not $url) { $introuvables += $j.Name; continue }
    $mods += [ordered]@{ file = $j.Name; sha1 = $h; size = $j.Length; url = $url }
}
if ($introuvables.Count) {
    Write-Host "Ces mods n'ont aucun lien de telechargement (ajoute-les via CurseForge ou Modrinth, ou copie un mod maison a jour dans mods-maison) :" -ForegroundColor Red
    $introuvables | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
    throw "Publication annulee."
}
Write-Host ("  {0} mods ({1} Modrinth, {2} CurseForge)" -f $mods.Count, ($mods | Where-Object { $_.url -like "*modrinth*" }).Count, ($mods | Where-Object { $_.url -notlike "*modrinth*" }).Count)

# --- 1b. Liste des mods du serveur (sans les mods "client seulement") -------
$projet = @{}   # sha1 -> id du projet Modrinth
foreach ($p in $mr.PSObject.Properties) { $projet[$p.Name] = $p.Value.project_id }
$ids = @($projet.Values | Sort-Object -Unique)
$clientSeul = @{}
for ($i = 0; $i -lt $ids.Count; $i += 50) {
    $lot = $ids[$i..([Math]::Min($i + 49, $ids.Count - 1))]
    $q = [Uri]::EscapeDataString((ConvertTo-Json @($lot) -Compress))
    foreach ($pr in (Invoke-RestMethod -Uri "https://api.modrinth.com/v2/projects?ids=$q" -UserAgent "rp-modpack-updater/1.0")) {
        if ($pr.server_side -eq "unsupported") { $clientSeul[$pr.id] = $true }
    }
}
$motifs = @()
$ex = Join-Path $Repo "serveur\exclus.txt"
if (Test-Path $ex) { $motifs = @(Get-Content $ex | Where-Object { $_.Trim() -and -not $_.StartsWith("#") } | ForEach-Object { $_.Trim() }) }
$serveur = @(); $modsClient = @()
foreach ($m in $mods) {
    $out = ($projet.ContainsKey($m.sha1) -and $clientSeul.ContainsKey($projet[$m.sha1]))
    foreach ($mo in $motifs) { if ($m.file -like $mo) { $out = $true } }
    if ($out) { $modsClient += $m.file } else { $serveur += $m.url }
}
New-Item -ItemType Directory -Force (Join-Path $Repo "serveur") | Out-Null
$entete = "# Mods du serveur RP - genere par Publier.ps1, ne pas modifier a la main`n"
$seul = Join-Path $Repo "serveur\mods-serveur-seulement.txt"
if (Test-Path $seul) { $serveur += @(Get-Content $seul | Where-Object { $_.Trim() -and -not $_.StartsWith("#") } | ForEach-Object { $_.Trim() }) }
[IO.File]::WriteAllText((Join-Path $Repo "serveur\mods.txt"), $entete + ($serveur -join "`n") + "`n", $Utf8)
Write-Host ("  Serveur : {0} mods ({1} mods client exclus)" -f $serveur.Count, $modsClient.Count)

# --- 2. Overrides : copier configs, packs, menu... -------------------------
Write-Host "Copie des configs..."
if (Test-Path $Overrides) { Remove-Item -Recurse -Force $Overrides }
New-Item -ItemType Directory -Force $Overrides | Out-Null
$files = @()
function Add-Override([string]$src, [string]$rel, [bool]$init) {
    $dst = Join-Path $Overrides $rel
    New-Item -ItemType Directory -Force (Split-Path -Parent $dst) | Out-Null
    Copy-Item -LiteralPath $src -Destination $dst -Force
    $script:files += [ordered]@{ path = $rel; sha1 = (Get-Sha1 $dst); init_only = $init }
}
foreach ($d in $Dossiers) {
    $root = Join-Path $Instance $d
    if (-not (Test-Path $root)) { continue }
    Get-ChildItem -LiteralPath $root -Recurse -File | ForEach-Object {
        $rel = $d + "/" + $_.FullName.Substring($root.Length + 1).Replace("\", "/")
        if (-not (Test-Exclu $rel)) { Add-Override $_.FullName $rel $false }
    }
}
foreach ($f in $PremiereFois) {
    $src = Join-Path $Instance $f
    if (Test-Path $src) { Add-Override $src $f $true }
}
# Le lanceur de mise a jour lui-meme
Add-Override (Join-Path $Repo "MettreAJour.bat") "MettreAJour.bat" $false
Write-Host ("  {0} fichiers" -f $files.Count)

# --- 3. Version + manifest --------------------------------------------------
$vf = Join-Path $Repo "version.txt"
$version = 1
if (Test-Path $vf) { $version = [int]([IO.File]::ReadAllText($vf).Trim()) + 1 }
$manifest = [ordered]@{
    version = "$version"
    minecraft = "1.20.1"
    forge = "47.4.28"
    date = (Get-Date -Format "yyyy-MM-dd HH:mm")
    mods = $mods
    overrides = $files
}
[IO.File]::WriteAllText((Join-Path $Repo "manifest.json"), ($manifest | ConvertTo-Json -Depth 5), $Utf8)
[IO.File]::WriteAllText($vf, "$version", $Utf8)
# Le modpack de l'admin est aussi a jour
[IO.File]::WriteAllText((Join-Path $Instance "modpack_version.txt"), "$version", $Utf8)
Write-Host "  Version $version" -ForegroundColor Green

# --- 4. Envoi sur GitHub ------------------------------------------------------
Push-Location $Repo
try {
    if (-not (Test-Path ".git")) { throw "Ce dossier n'est pas encore un depot git." }
    if ($SansEnvoi) { Write-Host "Version $version prete localement (rien n'a ete envoye)." -ForegroundColor Yellow; return }
    git add -A
    if (-not $Message) { $Message = "Version $version" }
    git commit -q -m $Message
    if (-not (git remote)) { Write-Host "Version $version prete (pas encore de depot GitHub relie, rien n'a ete envoye)." -ForegroundColor Yellow; return }
    # Recupere d'abord ce qui a ete modifie directement sur le site GitHub (ex : README)
    git -c core.editor=true pull --rebase -q
    if ($LASTEXITCODE -ne 0) { git rebase --abort 2>$null; throw "Conflit avec une modification faite sur GitHub : demande de l'aide." }
    git push -q
    if ($LASTEXITCODE -ne 0) { throw "Echec de l'envoi sur GitHub (git push)." }
    Write-Host "Version $version publiee ! Les joueurs verront l'alerte au prochain lancement." -ForegroundColor Green
} finally { Pop-Location }
