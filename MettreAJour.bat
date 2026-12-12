@echo off
title Mise a jour du modpack RP
rem Place ce fichier dans le dossier du profil CurseForge puis double-clique dessus.
set "INST=%~dp0."
set "PS1=%TEMP%\rp-mettre-a-jour.ps1"
powershell -NoProfile -ExecutionPolicy Bypass -Command "[Net.ServicePointManager]::SecurityProtocol='Tls12'; $ProgressPreference='SilentlyContinue'; try { Invoke-WebRequest -UseBasicParsing -Uri ('https://raw.githubusercontent.com/lol299/RP-ModPack/main/outils/MettreAJour.ps1?t=' + [DateTime]::UtcNow.Ticks) -OutFile $env:PS1 } catch { Write-Host 'Impossible de joindre GitHub. Verifie ta connexion Internet.' -ForegroundColor Red; Read-Host 'Appuie sur Entree pour fermer'; exit 1 }"
if errorlevel 1 exit /b 1
powershell -NoProfile -ExecutionPolicy Bypass -File "%PS1%" -Instance "%INST%"
