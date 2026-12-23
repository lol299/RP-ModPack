# =====================================================================
#  Publier.ps1 - publie le modpack RP sur GitHub (pour l'admin seulement)
#  Utilisation : clic droit > "Executer avec PowerShell", ou Publier.bat
# =====================================================================
param(
    [string]$Instance = "E:\Jeux\curseforge\Instances\RP",
    [string]$Message = "",
    [switch]$SansEnvoi,  # prepare tout mais n'envoie rien sur GitHub
    [switch]$Verifier,   # controle et affiche le resume, sans rien modifier
    [switch]$Oui         # ne demande pas de confirmation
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
# Nom d'un mod sans sa version : "epeeflottante-1.7.0.jar" -> "epeeflottante"
function Get-Base([string]$nom) { ($nom -replace '\.jar$', '') -replace '[-_ ]v?\d.*$', '' }

Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
function Read-Entree($zip, [string]$nom) {
    $e = $zip.GetEntry($nom)
    if (-not $e) { return $null }
    $lecteur = New-Object IO.StreamReader($e.Open())
    try { $lecteur.ReadToEnd() } finally { $lecteur.Dispose() }
}
# Identifiants fournis par un jar (et par ceux qu'il contient) et dependances obligatoires
function Read-Mod($zip, [bool]$racine) {
    $info = @{ ids = @(); inclus = @(); besoins = @() }
    $toml = Read-Entree $zip "META-INF/mods.toml"
    if ($toml) {
        $section = ""; $dep = $null
        foreach ($l in ($toml -split "`n")) {
            $l = $l.Trim()
            if ($l -match '^\[\[?\s*([^\]]+?)\s*\]') {
                $section = $Matches[1]
                $dep = if ($section -like "dependencies.*") { @{ id = ""; oblige = $false } } else { $null }
                if ($dep) { $info.besoins += $dep }
            }
            elseif ($l -match '^modId\s*=\s*["'']([^"'']+)') { if ($dep) { $dep.id = $Matches[1] } elseif ($section -eq "mods") { $info.ids += $Matches[1] } }
            elseif ($dep -and $l -match '^mandatory\s*=\s*"?true') { $dep.oblige = $true }
        }
    }
    $fabric = Read-Entree $zip "fabric.mod.json"
    if ($fabric) { try { $f = $fabric | ConvertFrom-Json; $info.inclus += $f.id; $info.inclus += @($f.provides) } catch { } }
    if ($racine) {
        foreach ($e in @($zip.Entries | Where-Object { $_.FullName -like "META-INF/jar*/*.jar" })) {
            $m = New-Object IO.MemoryStream; $flux = $e.Open(); $flux.CopyTo($m); $flux.Dispose()
            try {
                $z = New-Object IO.Compression.ZipArchive($m)
                $sous = Read-Mod $z $false
                $info.inclus += $sous.ids; $info.inclus += $sous.inclus
                $z.Dispose()
            } catch { }
        }
    }
    return $info
}

Write-Host "=== Publication du modpack ===" -ForegroundColor Cyan
if (-not (Test-Path (Join-Path $Instance "mods"))) { throw "Dossier mods introuvable dans $Instance" }

# --- 1. Mods : trouver un lien de telechargement pour chaque .jar ---------
Write-Host "Analyse des mods..."
$jars = Get-ChildItem -LiteralPath (Join-Path $Instance "mods") -Filter *.jar | Sort-Object Name
$hash = @{}
foreach ($j in $jars) { $hash[$j.Name] = Get-Sha1 $j.FullName }

# --- 1a. Controles : un probleme ici casserait le jeu de tous les joueurs -----
$fourni = @{}; $besoins = @(); $bloquant = @(); $alertes = @()
foreach ($j in $jars) {
    try {
        $z = [IO.Compression.ZipFile]::OpenRead($j.FullName)
        try { $info = Read-Mod $z $true } finally { $z.Dispose() }
    } catch { $bloquant += "$($j.Name) est illisible (telechargement incomplet ?)"; continue }
    foreach ($id in ($info.ids | Select-Object -Unique)) {
        if ($fourni[$id] -is [string]) { $bloquant += "Mod en double '$id' : $($fourni[$id]) et $($j.Name). Supprime l'ancienne version." }
        $fourni[$id] = $j.Name
    }
    foreach ($id in $info.inclus) { if ($id -and -not $fourni.ContainsKey($id)) { $fourni[$id] = $true } }
    foreach ($b in $info.besoins) { if ($b.oblige -and $b.id) { $besoins += @{ mod = $j.Name; id = $b.id } } }
}
foreach ($b in $besoins) {
    if ($b.id -notin @("forge", "minecraft", "java") -and -not $fourni.ContainsKey($b.id)) { $alertes += "$($b.mod) a besoin du mod '$($b.id)', qui est absent." }
}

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
$basesMaison = @{}; $maisonACopier = @()
if (Test-Path $maison) { Get-ChildItem -LiteralPath $maison -Filter *.jar | ForEach-Object { $basesMaison[(Get-Base $_.Name)] = $true } }
$mods = @(); $introuvables = @()
foreach ($j in $jars) {
    $h = $hash[$j.Name]
    $url = $null
    if ($basesMaison.ContainsKey((Get-Base $j.Name))) {
        # Nouvelle version d'un mod maison : le jar de l'instance sera copie dans le depot
        $local = Join-Path $maison $j.Name
        if (-not (Test-Path -LiteralPath $local) -or (Get-Sha1 $local) -ne $h) { $maisonACopier += $j }
        $url = "https://raw.githubusercontent.com/lol299/RP-ModPack/main/mods-maison/" + [Uri]::EscapeDataString($j.Name)
    }
    elseif ($mrUrl.ContainsKey($h)) { $url = $mrUrl[$h] }
    elseif ($cfUrl.ContainsKey($j.Name)) { $url = $cfUrl[$j.Name] }
    if (-not $url) { $introuvables += $j.Name; continue }
    $mods += [ordered]@{ file = $j.Name; sha1 = $h; size = $j.Length; url = $url }
}
if ($introuvables.Count) {
    foreach ($b in $bloquant) { Write-Host "  PROBLEME : $b" -ForegroundColor Red }
    Write-Host "Ces mods n'ont aucun lien de telechargement (ajoute-les via CurseForge ou Modrinth, ou copie un nouveau mod maison dans mods-maison) :" -ForegroundColor Red
    $introuvables | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
    Write-Host "Publication annulee, rien n'a ete modifie." -ForegroundColor Red
    exit 1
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
$entete = "# Mods du serveur RP - genere par Publier.ps1, ne pas modifier a la main`n"
$seul = Join-Path $Repo "serveur\mods-serveur-seulement.txt"
if (Test-Path $seul) { $serveur += @(Get-Content $seul | Where-Object { $_.Trim() -and -not $_.StartsWith("#") } | ForEach-Object { $_.Trim() }) }
Write-Host ("  Serveur : {0} mods ({1} mods client exclus)" -f $serveur.Count, $modsClient.Count)

# --- 1c. Resume et confirmation (rien n'a encore ete modifie) ---------------
$cheminManifest = Join-Path $Repo "manifest.json"
$ancien = $null
if (Test-Path $cheminManifest) { $ancien = [IO.File]::ReadAllText($cheminManifest) | ConvertFrom-Json }
$avant = @{}; $configAvant = @{}
if ($ancien) {
    foreach ($m in $ancien.mods) { $avant[$m.file] = $m.sha1 }
    foreach ($o in $ancien.overrides) { $configAvant[$o.path] = $o.sha1 }
}
$apres = @{}; foreach ($m in $mods) { $apres[$m.file] = $m }
$plus = @($mods | Where-Object { $avant[$_.file] -ne $_.sha1 })
$moins = @($avant.Keys | Where-Object { -not $apres.ContainsKey($_) } | Sort-Object)
$configs = @(); $vus = @{}
foreach ($d in $Dossiers) {
    $root = Join-Path $Instance $d
    if (-not (Test-Path $root)) { continue }
    foreach ($f in Get-ChildItem -LiteralPath $root -Recurse -File) {
        $rel = $d + "/" + $f.FullName.Substring($root.Length + 1).Replace("\", "/")
        if (Test-Exclu $rel) { continue }
        $vus[$rel] = $true
        if ($configAvant[$rel] -ne (Get-Sha1 $f.FullName)) { $configs += $rel }
    }
}
$configsRetirees = @($configAvant.Keys | Where-Object { -not $vus.ContainsKey($_) -and $_ -notin ($PremiereFois + "MettreAJour.bat") })

# Les nouveaux liens doivent vraiment marcher, sinon la mise a jour echoue chez les joueurs
foreach ($m in $plus) {
    if ($m.url -like "*/mods-maison/*") { continue }
    try {
        $rep = Invoke-WebRequest -Method Head -Uri $m.url -UseBasicParsing -UserAgent "rp-modpack-updater/1.0"
        $taille = [long](@($rep.Headers["Content-Length"])[0])
        if ($taille -gt 0 -and $taille -ne $m.size) { $bloquant += "$($m.file) : le fichier en ligne n'est pas le meme que le tien." }
    } catch { $bloquant += "$($m.file) : lien de telechargement mort ($($m.url))" }
}

Write-Host ""
Write-Host "=== Ce qui va changer pour les joueurs et le serveur ===" -ForegroundColor Cyan
$restants = New-Object Collections.ArrayList; $moins | ForEach-Object { [void]$restants.Add($_) }
foreach ($m in $plus) {
    $vieux = @($restants | Where-Object { (Get-Base $_) -eq (Get-Base $m.file) })
    if ($vieux.Count) { $restants.Remove($vieux[0]); Write-Host "  mis a jour : $($vieux[0])  ->  $($m.file)" -ForegroundColor Yellow }
    elseif ($avant.ContainsKey($m.file)) { Write-Host "  modifie    : $($m.file)" -ForegroundColor Yellow }
    else { Write-Host "  AJOUTE     : $($m.file)" -ForegroundColor Green }
}
foreach ($x in $restants) { Write-Host "  RETIRE     : $x" -ForegroundColor Red }
foreach ($x in ($configs | Select-Object -First 15)) { Write-Host "  config     : $x" -ForegroundColor Gray }
if ($configs.Count -gt 15) { Write-Host "  ... et $($configs.Count - 15) autres configs" -ForegroundColor Gray }
foreach ($x in $configsRetirees) { Write-Host "  config retiree : $x" -ForegroundColor Red }
if (-not ($plus.Count + $moins.Count + $configs.Count + $configsRetirees.Count)) { Write-Host "  Aucun mod ni config n'a change." }
Write-Host ""
foreach ($a in $alertes) { Write-Host "  ATTENTION : $a" -ForegroundColor Yellow }
if ($bloquant.Count) {
    foreach ($b in $bloquant) { Write-Host "  PROBLEME : $b" -ForegroundColor Red }
    Write-Host "Publication annulee, rien n'a ete modifie." -ForegroundColor Red
    exit 1
}
if ($Verifier) { Write-Host "Verification terminee, rien n'a ete modifie." -ForegroundColor Green; return }
if (-not $Oui -and -not $SansEnvoi) {
    Write-Host "Conseil : essaie d'abord ces mods en solo. Le serveur les prendra a son prochain redemarrage." -ForegroundColor Cyan
    if ((Read-Host "Publier ces changements ? (o/n)") -notmatch '^\s*[oOyY]') { Write-Host "Annule, rien n'a ete modifie." -ForegroundColor Yellow; return }
}

# --- 1d. Ecriture : mods maison et liste du serveur ---------------------------
foreach ($j in $maisonACopier) {
    Get-ChildItem -LiteralPath $maison -Filter *.jar | Where-Object { (Get-Base $_.Name) -eq (Get-Base $j.Name) } | Remove-Item -Force
    Copy-Item -LiteralPath $j.FullName -Destination (Join-Path $maison $j.Name) -Force
}
New-Item -ItemType Directory -Force (Join-Path $Repo "serveur") | Out-Null
[IO.File]::WriteAllText((Join-Path $Repo "serveur\mods.txt"), $entete + ($serveur -join "`n") + "`n", $Utf8)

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
# Le plus grand des deux : un version.txt vide ou abime ne fait pas repartir a 1
$connues = @(0)
if (Test-Path $vf) { $lu = 0; if ([int]::TryParse([IO.File]::ReadAllText($vf).Trim(), [ref]$lu)) { $connues += $lu } }
if ($ancien) { $connues += [int]$ancien.version }
$version = ($connues | Measure-Object -Maximum).Maximum + 1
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
