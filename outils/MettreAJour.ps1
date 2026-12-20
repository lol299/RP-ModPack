# =====================================================================
#  MettreAJour.ps1 - met a jour le modpack RP depuis GitHub
#  Lance par MettreAJour.bat (place dans le dossier du profil CurseForge)
# =====================================================================
param(
    [Parameter(Mandatory = $true)][string]$Instance,
    [string]$Source = ""   # test local : dossier du depot au lieu de GitHub
)
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Base = "https://raw.githubusercontent.com/lol299/RP-ModPack/main"
$Zip  = "https://github.com/lol299/RP-ModPack/archive/refs/heads/main.zip"
$Instance = (Resolve-Path -LiteralPath $Instance.Trim('"')).Path.TrimEnd('\')
$Mods = Join-Path $Instance "mods"
$EtatDir = Join-Path $Instance ".maj"
$EtatFile = Join-Path $EtatDir "etat.json"
$Utf8 = New-Object System.Text.UTF8Encoding($false)
$Ua = "rp-modpack-updater/1.0"

function Get-Sha1([string]$path) { (Get-FileHash -Algorithm SHA1 -LiteralPath $path).Hash.ToLower() }
function Fin([string]$msg, [string]$color) { Write-Host ""; Write-Host $msg -ForegroundColor $color; Write-Host ""; if (-not $env:RP_MAJ_SANS_PAUSE) { Read-Host "Appuie sur Entree pour fermer" | Out-Null }; exit }

Write-Host "==============================================" -ForegroundColor Cyan
Write-Host "   Mise a jour du modpack RP" -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan

# --- Minecraft doit etre ferme ------------------------------------------------
function Test-JeuOuvert {
    [bool](Get-CimInstance Win32_Process -Filter "name='javaw.exe' or name='java.exe'" -ErrorAction SilentlyContinue |
           Where-Object { $_.CommandLine -and $_.CommandLine -like "*$Instance*" })
}
if (Test-JeuOuvert) {
    # Lance depuis le bouton du jeu : on attend que Minecraft se ferme (2 minutes max)
    Write-Host "En attente de la fermeture de Minecraft..." -ForegroundColor Yellow
    $t0 = Get-Date
    while ((Test-JeuOuvert) -and ((Get-Date) - $t0).TotalSeconds -lt 120) { Start-Sleep -Seconds 1 }
    if (Test-JeuOuvert) { Fin "Minecraft est encore ouvert ! Ferme le jeu puis relance MettreAJour.bat." "Red" }
    Start-Sleep -Seconds 5   # laisse Windows liberer les fichiers des mods
}

# --- Lire la version en ligne ----------------------------------------------------
try {
    if ($Source) { $txt = [IO.File]::ReadAllText((Join-Path $Source "manifest.json")) }
    else {
        $r = Invoke-WebRequest -Uri "$Base/manifest.json?t=$([DateTime]::UtcNow.Ticks)" -UserAgent $Ua -UseBasicParsing
        $txt = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
    }
    $manifest = $txt | ConvertFrom-Json
} catch { Fin "Impossible de joindre GitHub. Verifie ta connexion Internet." "Red" }
$vf = Join-Path $Instance "modpack_version.txt"
$locale = if (Test-Path $vf) { [IO.File]::ReadAllText($vf).Trim() } else { "aucune" }
Write-Host "Version installee : $locale    Version en ligne : $($manifest.version)"

$etat = @{ mods = @(); overrides = @{} }
if (Test-Path $EtatFile) {
    $e = [IO.File]::ReadAllText($EtatFile) | ConvertFrom-Json
    $etat.mods = @($e.mods)
    foreach ($p in $e.overrides.PSObject.Properties) { $etat.overrides[$p.Name] = $p.Value }
}

# --- 1. Mods -------------------------------------------------------------------------
New-Item -ItemType Directory -Force $Mods | Out-Null
$voulus = @{}
foreach ($m in $manifest.mods) { $voulus[$m.file] = $m }

# Retirer les mods qui ne font plus partie du modpack (deplaces, pas supprimes)
$retires = Join-Path $Instance "mods_retires"
foreach ($j in Get-ChildItem -LiteralPath $Mods -Filter *.jar) {
    if (-not $voulus.ContainsKey($j.Name)) {
        New-Item -ItemType Directory -Force $retires | Out-Null
        Move-Item -LiteralPath $j.FullName -Destination (Join-Path $retires $j.Name) -Force
        Write-Host "  - retire : $($j.Name)" -ForegroundColor DarkYellow
    }
}
# Telecharger les mods manquants ou differents
$tmp = Join-Path $EtatDir "telechargement"
New-Item -ItemType Directory -Force $tmp | Out-Null
$n = 0; $total = $manifest.mods.Count; $erreurs = @()
foreach ($m in $manifest.mods) {
    $n++
    $dst = Join-Path $Mods $m.file
    if ((Test-Path -LiteralPath $dst) -and ((Get-Sha1 $dst) -eq $m.sha1)) { continue }
    Write-Host ("  + [{0}/{1}] {2}" -f $n, $total, $m.file) -ForegroundColor Green
    # Nom temporaire sans caracteres speciaux : -OutFile prend [ ] pour des jokers
    $t = Join-Path $tmp ("mod_{0}.tmp" -f $n)
    try {
        Invoke-WebRequest -Uri $m.url -OutFile $t -UserAgent $Ua -UseBasicParsing
        if ((Get-Sha1 $t) -ne $m.sha1) { throw "fichier corrompu" }
        Move-Item -LiteralPath $t -Destination $dst -Force
    } catch {
        $erreurs += $m.file
        Write-Host "    ECHEC : $($_.Exception.Message)" -ForegroundColor Red
        Remove-Item -LiteralPath $t -Force -ErrorAction SilentlyContinue
    }
}

# --- 2. Configs, menu, packs... -----------------------------------------------------
Write-Host "Verification des configs..."
$aEcrire = @()
foreach ($o in $manifest.overrides) {
    $dst = Join-Path $Instance ($o.path -replace '/', '\')
    $existe = Test-Path -LiteralPath $dst
    if ($o.init_only) { if (-not $existe) { $aEcrire += $o }; continue }
    if (-not $existe) { $aEcrire += $o; continue }
    # On ne remplace que ce que l'admin a modifie depuis la derniere mise a jour
    if ($etat.overrides[$o.path] -ne $o.sha1 -and (Get-Sha1 $dst) -ne $o.sha1) { $aEcrire += $o }
}
if ($aEcrire.Count) {
    Write-Host "  Telechargement de $($aEcrire.Count) fichier(s) de config..."
    $zipFile = Join-Path $tmp "modpack.zip"
    $ext = Join-Path $tmp "extrait"
    try {
        if ($Source) { $src = Join-Path $Source "overrides" }
        else {
            Invoke-WebRequest -Uri $Zip -OutFile $zipFile -UserAgent $Ua -UseBasicParsing
            if (Test-Path $ext) { Remove-Item -Recurse -Force $ext }
            Add-Type -AssemblyName System.IO.Compression.FileSystem
            [IO.Compression.ZipFile]::ExtractToDirectory($zipFile, $ext)
            $src = Join-Path (Get-ChildItem -LiteralPath $ext -Directory | Select-Object -First 1).FullName "overrides"
        }
        foreach ($o in $aEcrire) {
            $from = Join-Path $src ($o.path -replace '/', '\')
            $to = Join-Path $Instance ($o.path -replace '/', '\')
            New-Item -ItemType Directory -Force (Split-Path -Parent $to) | Out-Null
            Copy-Item -LiteralPath $from -Destination $to -Force
        }
    } catch {
        $erreurs += "configs"
        Write-Host "    ECHEC des configs : $($_.Exception.Message)" -ForegroundColor Red
    }
}
# Fichiers de config retires du modpack (supprimes seulement s'ils n'ont pas ete modifies)
$garder = @{}; foreach ($o in $manifest.overrides) { $garder[$o.path] = $true }
foreach ($p in @($etat.overrides.Keys)) {
    if ($garder.ContainsKey($p)) { continue }
    $f = Join-Path $Instance ($p -replace '/', '\')
    if ((Test-Path -LiteralPath $f) -and (Get-Sha1 $f) -eq $etat.overrides[$p]) { Remove-Item -LiteralPath $f -Force }
}
Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue

# --- 3. Fin ------------------------------------------------------------------------------
if ($erreurs.Count) { Fin "La mise a jour n'est pas complete ($($erreurs.Count) erreur(s)). Relance MettreAJour.bat." "Red" }
$nouvelEtat = [ordered]@{ version = $manifest.version; mods = @($manifest.mods | ForEach-Object { $_.file }); overrides = [ordered]@{} }
foreach ($o in $manifest.overrides) { $nouvelEtat.overrides[$o.path] = $o.sha1 }
[IO.File]::WriteAllText($EtatFile, ($nouvelEtat | ConvertTo-Json -Depth 4), $Utf8)
[IO.File]::WriteAllText($vf, "$($manifest.version)", $Utf8)
Fin "Modpack a jour (version $($manifest.version)) ! Tu peux lancer le jeu depuis CurseForge." "Green"
