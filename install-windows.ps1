# HomeDock - instalator serwera dla Windows (PowerShell 5.1+)
#
#   irm https://github.com/diablak04/hackathon/releases/latest/download/install.ps1 | iex
#
# install.ps1 to krótki starter w ASCII: pobiera ten plik jako UTF-8 (irm w PowerShellu 5.1 psuje polskie znaki)
# i go uruchamia. Ten plik można też uruchomić bezpośrednio: powershell -ExecutionPolicy Bypass -File install-windows.ps1
#
# Ustawienia przez zmienne środowiskowe (przed poleceniem, np. $env:HOMEDOCK_PORT = "8090"):
#   HOMEDOCK_DIR        katalog instalacji (domyślnie %LOCALAPPDATA%\HomeDock)
#   HOMEDOCK_PORT       port serwera (domyślnie 8080)
#   HOMEDOCK_VERSION    konkretne wydanie zamiast najnowszego
#   HOMEDOCK_YES=1      bez pytań
#   HOMEDOCK_UNINSTALL=1  odinstalowanie
#   HOMEDOCK_AI (ollama|remote|openai), HOMEDOCK_OLLAMA_URL, HOMEDOCK_MODEL, HOMEDOCK_OPENAI_KEY, HOMEDOCK_STT_KEY
#
# Ponowne uruchomienie = aktualizacja. Baza (data\) i konfiguracja (.env) zostają.

function Install-HomeDock {
  $ErrorActionPreference = "Stop"
  $ProgressPreference = "SilentlyContinue"
  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

  $Repo = if ($env:HOMEDOCK_REPO) { $env:HOMEDOCK_REPO } else { "diablak04/hackathon" }
  $Version = if ($env:HOMEDOCK_VERSION) { $env:HOMEDOCK_VERSION } else { "latest" }
  $Dir = if ($env:HOMEDOCK_DIR) { $env:HOMEDOCK_DIR } else { Join-Path $env:LOCALAPPDATA "HomeDock" }
  $Port = if ($env:HOMEDOCK_PORT) { [int]$env:HOMEDOCK_PORT } else { 8080 }
  $Yes = $env:HOMEDOCK_YES -eq "1"
  $TaskName = "HomeDock"
  $script:Step = 0

  function Step($t) { $script:Step++; Write-Host ""; Write-Host "[$($script:Step)/7] $t" -ForegroundColor White }
  function Ok($t) { Write-Host "  + $t" -ForegroundColor Green }
  function Info($t) { Write-Host "  $t" -ForegroundColor DarkGray }
  function Warn($t) { Write-Host "  ! $t" -ForegroundColor Yellow }
  function Fail($t) { Write-Host ""; Write-Host "Błąd: $t" -ForegroundColor Red; Write-Host "Napraw problem i uruchom polecenie jeszcze raz - nic się nie zepsuje."; throw "HomeDock: $t" }
  function Ask($q, $def) {
    if ($Yes) { return $def }
    $suffix = if ($def) { " [$def]" } else { "" }
    $a = Read-Host "  $q$suffix"
    if ([string]::IsNullOrWhiteSpace($a)) { return $def } else { return $a.Trim() }
  }
  function AskSecret($q) {
    if ($Yes) { return "" }
    $s = Read-Host "  $q" -AsSecureString
    $b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b).Trim() } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) }
  }
  function Confirm($q, $def = "T") { return (Ask "$q (t/n)" $def) -match "^[tTyY]" }
  function Run($exe, [string[]]$argv, $log) {
    # Natywne programy przez Start-Process: w PowerShellu 5.1 stderr nie zamienia się w wyjątki.
    $out = if ($log) { $log } else { [IO.Path]::GetTempFileName() }
    $p = Start-Process -FilePath $exe -ArgumentList $argv -NoNewWindow -Wait -PassThru -RedirectStandardOutput $out -RedirectStandardError "$out.err"
    if ($log) { Get-Content "$out.err" -ErrorAction SilentlyContinue | Add-Content $log }
    Remove-Item "$out.err" -ErrorAction SilentlyContinue
    return $p.ExitCode
  }
  function Output($exe, [string[]]$argv) {
    $tmp = [IO.Path]::GetTempFileName()
    $null = Run $exe $argv $tmp
    $text = Get-Content $tmp -Raw -ErrorAction SilentlyContinue
    Remove-Item $tmp -ErrorAction SilentlyContinue
    return "$text"
  }
  function Http($url, $headers = @{}) {
    try { return (Invoke-WebRequest -UseBasicParsing -Uri $url -Headers $headers -TimeoutSec 10).StatusCode } catch {
      if ($_.Exception.Response) { return [int]$_.Exception.Response.StatusCode } else { return 0 }
    }
  }
  function Download($url, $file) {
    for ($i = 1; $i -le 3; $i++) {
      try { Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $file; return } catch { if ($i -eq 3) { throw } Start-Sleep 2 }
    }
  }
  function RamGb { [int]((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB) }
  function LanIp {
    $cfg = Get-NetIPConfiguration -ErrorAction SilentlyContinue | Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq "Up" } | Select-Object -First 1
    if ($cfg) { return $cfg.IPv4Address.IPAddress | Select-Object -First 1 } else { return "localhost" }
  }
  function Stop-HomeDock {
    $t = Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
    if ($t) { Stop-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue }
    Get-CimInstance Win32_Process -Filter "Name='javaw.exe' OR Name='java.exe'" -ErrorAction SilentlyContinue |
      Where-Object { $_.CommandLine -like "*$Dir*app.jar*" } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
  }

  # ------------------------------------------------------------ odinstalowanie
  if ($env:HOMEDOCK_UNINSTALL -eq "1") {
    Write-Host "Odinstalowanie HomeDock z $Dir" -ForegroundColor White
    Stop-HomeDock
    Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false -ErrorAction SilentlyContinue
    $userPath = [Environment]::GetEnvironmentVariable("Path", "User")
    if ($userPath -like "*$Dir*") { [Environment]::SetEnvironmentVariable("Path", (($userPath -split ";") | Where-Object { $_ -ne $Dir }) -join ";", "User") }
    if ((Test-Path "$Dir\data") -and -not (Confirm "Usunąć też bazę (domownicy, twarze, automatyzacje)?" "n")) {
      Get-ChildItem $Dir -Force | Where-Object { $_.Name -notin @("data", ".env") } | Remove-Item -Recurse -Force
      Ok "Usunięto program. Baza i .env zostały w $Dir"
    } else {
      Remove-Item $Dir -Recurse -Force -ErrorAction SilentlyContinue; Ok "Usunięto $Dir"
    }
    Info "Ollama i modele zostały - usuń je osobno, jeśli nie są potrzebne."
    return
  }

  Write-Host ""
  Write-Host "HomeDock" -ForegroundColor White -NoNewline; Write-Host " - hub domowy z asystentem AI" -ForegroundColor DarkGray
  Write-Host "Instalacja do $Dir (port $Port). Ponowne uruchomienie aktualizuje program, dane zostają." -ForegroundColor DarkGray

  New-Item -ItemType Directory -Force "$Dir\data", "$Dir\logs" | Out-Null
  $Upgrade = Test-Path "$Dir\app.jar"
  if ($Upgrade) { Stop-HomeDock }
  $Arch = if ($env:PROCESSOR_ARCHITECTURE -eq "ARM64") { "aarch64" } else { "x64" }

  # ------------------------------------------------------------ 1. Java
  Step "Java 21"
  function JavaOk($exe) {
    if (-not $exe -or -not (Test-Path $exe)) { return $false }
    $v = Output $exe @("-version")
    if (-not $v) { $v = (& cmd /c "`"$exe`" -version 2>&1") -join " " }
    return ($v -match 'version "(\d+)') -and ([int]$Matches[1] -ge 21)
  }
  $Java = $null
  $sysJava = (Get-Command java -ErrorAction SilentlyContinue).Source
  foreach ($c in @("$Dir\jre\bin\java.exe", $sysJava, "$env:JAVA_HOME\bin\java.exe")) {
    if (JavaOk $c) { $Java = $c; break }
  }
  if ($Java) { Ok "Jest: $Java" } else {
    Info "Pobieram środowisko Java 21 (Eclipse Temurin) do $Dir\jre."
    $zip = Join-Path $env:TEMP "homedock-jre.zip"
    try { Download "https://api.adoptium.net/v3/binary/latest/21/ga/windows/$Arch/jre/hotspot/normal/eclipse" $zip } catch { Fail "Nie udało się pobrać Javy. Sprawdź internet albo zainstaluj Javę 21 samodzielnie." }
    $tmp = Join-Path $env:TEMP "homedock-jre"; Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    Expand-Archive $zip $tmp -Force
    Remove-Item "$Dir\jre" -Recurse -Force -ErrorAction SilentlyContinue
    Move-Item (Get-ChildItem $tmp -Directory | Select-Object -First 1).FullName "$Dir\jre"
    Remove-Item $zip, $tmp -Recurse -Force -ErrorAction SilentlyContinue
    $Java = "$Dir\jre\bin\java.exe"
    if (-not (JavaOk $Java)) { Fail "Pobrana Java nie działa na tym komputerze." }
    Ok "Zainstalowano Javę 21"
  }
  $Javaw = Join-Path (Split-Path $Java) "javaw.exe"

  # ------------------------------------------------------------ 2. Python
  Step "Python - głos asystenta i słowo `"Hey Jarvis`""
  $Voice = $true
  function PyOk($exe, [string[]]$pre = @()) {
    if (-not $exe) { return $false }
    try { return (Run $exe ($pre + @("-c", "import sys; sys.exit(0 if sys.version_info >= (3, 9) else 1)")) $null) -eq 0 } catch { return $false }
  }
  $Py = $null; $PyPre = @()
  $launcher = (Get-Command py -ErrorAction SilentlyContinue).Source
  $python = (Get-Command python -ErrorAction SilentlyContinue).Source
  if ($launcher -and (PyOk $launcher @("-3"))) { $Py = $launcher; $PyPre = @("-3") }
  elseif ($python -and $python -notlike "*WindowsApps*" -and (PyOk $python)) { $Py = $python }
  if (-not $Py) {
    $winget = (Get-Command winget -ErrorAction SilentlyContinue).Source
    if ($winget -and (Confirm "Brak Pythona. Zainstalować Python 3.12 (winget)?")) {
      $null = Run $winget @("install", "-e", "--id", "Python.Python.3.12", "--scope", "user", "--silent", "--accept-package-agreements", "--accept-source-agreements") "$Dir\logs\python-install.log"
      $candidate = Join-Path $env:LOCALAPPDATA "Programs\Python\Python312\python.exe"
      if (PyOk $candidate) { $Py = $candidate }
    }
  }
  if ($Py) {
    Remove-Item "$Dir\venv" -Recurse -Force -ErrorAction SilentlyContinue
    if ((Run $Py ($PyPre + @("-m", "venv", "$Dir\venv")) "$Dir\logs\pip.log") -ne 0) { $Py = $null }
  }
  if (-not $Py) {
    $Voice = $false
    Warn "Brak Pythona 3.9+. Hub będzie działał, ale bez głosu asystenta i bez `"Hey Jarvis`"."
    Warn "Zainstaluj Pythona z python.org i uruchom instalator jeszcze raz."
  } else {
    $Vpy = "$Dir\venv\Scripts\python.exe"
    Info "Instaluję edge-tts i openWakeWord (to chwilę potrwa)..."
    $log = "$Dir\logs\pip.log"
    $null = Run $Vpy @("-m", "pip", "install", "-q", "--upgrade", "pip") $log
    $ok = (Run $Vpy @("-m", "pip", "install", "-q", "edge-tts", "onnxruntime", "numpy", "scipy", "scikit-learn", "tqdm", "requests") $log) -eq 0
    if ($ok) { $ok = (Run $Vpy @("-m", "pip", "install", "-q", "--no-deps", "openwakeword==0.6.0") $log) -eq 0 }
    if ($ok) { $ok = (Run $Vpy @("-c", "import openwakeword.utils as u; u.download_models(['hey_jarvis'])") $log) -eq 0 }
    if ($ok) { Ok "Głos (edge-tts) i model `"Hey Jarvis`" gotowe" } else {
      $Voice = $false; Warn "Instalacja pakietów głosowych nie powiodła się (szczegóły: $log). Hub ruszy bez głosu."
    }
  }

  # ------------------------------------------------------------ 3. konfiguracja
  Step "Konfiguracja i klucze"
  $EnvFile = "$Dir\.env"
  $DirFwd = $Dir -replace "\\", "/"
  $KeepEnv = $false
  if ((Test-Path $EnvFile) -and ($Yes -or (Confirm "Znalazłem poprzednią konfigurację. Zostawić ją?"))) { $KeepEnv = $true; Ok "Zostawiam $EnvFile" }

  if (-not $KeepEnv) {
    while ((Http "http://localhost:$Port/") -ne 0) {
      Warn "Port $Port jest zajęty przez inny program."
      if ($Yes) { Fail "Wybierz inny port: `$env:HOMEDOCK_PORT" }
      $Port = [int](Ask "Inny port" ($Port + 1))
    }
    $DefaultModel = if ((RamGb) -lt 12) { "qwen3:4b" } else { "qwen3:8b" }
    $Ai = $env:HOMEDOCK_AI
    if (-not $Ai) {
      if ($Yes) { $Ai = "ollama" } else {
        Write-Host ""; Write-Host "  Gdzie ma działać model AI?" -ForegroundColor White
        Write-Host "    1) Lokalnie, przez Ollamę - nic nie wychodzi z domu (zalecane)"
        Write-Host "    2) Ollama na innym komputerze w sieci"
        Write-Host "    3) OpenAI (klucz API, płatne)"
        $Ai = switch (Ask "Wybór" "1") { "2" { "remote" } "3" { "openai" } default { "ollama" } }
      }
    }
    $OllamaUrl = if ($env:HOMEDOCK_OLLAMA_URL) { $env:HOMEDOCK_OLLAMA_URL } else { "http://localhost:11434" }
    $Model = if ($env:HOMEDOCK_MODEL) { $env:HOMEDOCK_MODEL } else { $DefaultModel }
    $OpenAiKey = $env:HOMEDOCK_OPENAI_KEY
    switch ($Ai) {
      "remote" { $OllamaUrl = Ask "Adres Ollamy" "http://192.168.1.10:11434"; $Model = Ask "Model" $Model }
      "openai" {
        if (-not $OpenAiKey) { $OpenAiKey = AskSecret "Klucz OpenAI (platform.openai.com/api-keys)" }
        if (-not $OpenAiKey) { Fail "Brak klucza OpenAI (HOMEDOCK_OPENAI_KEY)." }
        if ((Http "https://api.openai.com/v1/models" @{ Authorization = "Bearer $OpenAiKey" }) -eq 200) { Ok "Klucz OpenAI działa" } else { Warn "OpenAI nie przyjął klucza - sprawdź go później w $EnvFile" }
      }
      default { $Model = Ask "Model Ollamy" $Model }
    }
    $SttKey = $env:HOMEDOCK_STT_KEY
    if (-not $SttKey -and -not $Yes) {
      Write-Host ""; Write-Host "  Rozpoznawanie mowy - Whisper przez Groq, darmowy klucz: https://console.groq.com/keys" -ForegroundColor White
      $SttKey = AskSecret "Klucz Groq (Enter = pomiń, polecenia głosowe będą wyłączone)"
    }
    if ($SttKey) {
      if ((Http "https://api.groq.com/openai/v1/models" @{ Authorization = "Bearer $SttKey" }) -eq 200) { Ok "Klucz Groq działa" } else { Warn "Groq nie przyjął klucza - możesz go poprawić później w $EnvFile" }
    } else { Warn "Bez klucza Groq asystent przyjmuje tylko polecenia tekstowe." }

    $bytes = New-Object byte[] 16; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $SensorKey = -join ($bytes | ForEach-Object { $_.ToString("x2") })
    $lines = @("# HomeDock - konfiguracja serwera ($(Get-Date -Format 'yyyy-MM-dd HH:mm'))", "# Po zmianie: homedock restart", "SERVER_PORT=$Port")
    if ($Ai -eq "openai") { $lines += "HUB_AI_PROVIDER=openai", "OPENAI_API_KEY=$OpenAiKey" }
    else { $lines += "HUB_AI_PROVIDER=ollama", "OLLAMA_BASE_URL=$OllamaUrl", "OLLAMA_MODEL=$Model" }
    if ($SttKey) { $lines += "STT_API_KEY=$SttKey" }
    $lines += "# Ten sam klucz wpisz w esp32/secrets.h czujnika", "SENSOR_KEY=$SensorKey", "FRONTEND_DIR=$DirFwd/web"
    if ($Voice) { $lines += "hub.tts.python=$DirFwd/venv/Scripts/python.exe" }
    [IO.File]::WriteAllLines($EnvFile, $lines, (New-Object Text.UTF8Encoding $false))
    # Tylko bieżący użytkownik może czytać klucze.
    $null = Run "icacls.exe" @("`"$EnvFile`"", "/inheritance:r", "/grant:r", "`"$($env:USERNAME):F`"") $null
    Ok "Zapisano $EnvFile"
  } else {
    $envText = Get-Content $EnvFile
    function EnvGet($k) { ($envText | Where-Object { $_ -match "^$([regex]::Escape($k))=" } | Select-Object -Last 1) -replace "^[^=]+=", "" }
    $Ai = EnvGet "HUB_AI_PROVIDER"; if (-not $Ai) { $Ai = "ollama" }
    $OllamaUrl = EnvGet "OLLAMA_BASE_URL"; if (-not $OllamaUrl) { $OllamaUrl = "http://localhost:11434" }
    $Model = EnvGet "OLLAMA_MODEL"; if (-not $Model) { $Model = "qwen3:8b" }
    $p = EnvGet "SERVER_PORT"; if ($p) { $Port = [int]$p }
    if ($Ai -eq "ollama" -and $OllamaUrl -notmatch "localhost|127\.0\.0\.1") { $Ai = "remote" }
    if ($Voice -and -not ($envText -match "^hub\.tts\.python=")) { Add-Content $EnvFile "hub.tts.python=$DirFwd/venv/Scripts/python.exe" }
  }

  # ------------------------------------------------------------ 4. Ollama
  Step "Model AI"
  if ($Ai -eq "ollama") {
    $ollama = (Get-Command ollama -ErrorAction SilentlyContinue).Source
    if (-not $ollama -and (Test-Path "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe")) { $ollama = "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe" }
    if ((Http "$OllamaUrl/api/tags") -ne 200) {
      if (-not $ollama) {
        if (-not (Confirm "Ollama nie jest zainstalowana. Zainstalować teraz?")) { Fail "Bez Ollamy lokalny model nie ruszy. Wybierz OpenAI albo zainstaluj Ollamę." }
        $setup = Join-Path $env:TEMP "OllamaSetup.exe"
        Info "Pobieram Ollamę..."
        Download "https://ollama.com/download/OllamaSetup.exe" $setup
        $null = Run $setup @("/VERYSILENT", "/NORESTART", "/SUPPRESSMSGBOXES") "$Dir\logs\ollama-install.log"
        $ollama = "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe"
        if (-not (Test-Path $ollama)) { Fail "Instalacja Ollamy nie powiodła się. Pobierz ją z https://ollama.com/download" }
      }
      Start-Process -FilePath $ollama -ArgumentList "serve" -WindowStyle Hidden
      for ($i = 0; $i -lt 30 -and (Http "$OllamaUrl/api/tags") -ne 200; $i++) { Start-Sleep 1 }
    }
    if ((Http "$OllamaUrl/api/tags") -ne 200) { Fail "Ollama nie odpowiada pod $OllamaUrl" }
    $tags = (Invoke-WebRequest -UseBasicParsing "$OllamaUrl/api/tags").Content
    if ($tags -match [regex]::Escape("`"$Model`"")) { Ok "Model $Model już jest" } else {
      Info "Pobieram $Model - kilka GB, pierwszy raz może potrwać."
      if ($ollama) { & $ollama pull $Model; if ($LASTEXITCODE -ne 0) { Fail "Nie udało się pobrać modelu $Model" } }
      else { Invoke-WebRequest -UseBasicParsing -Method Post "$OllamaUrl/api/pull" -Body "{`"name`":`"$Model`",`"stream`":false}" -TimeoutSec 3600 | Out-Null }
      Ok "Model $Model gotowy"
    }
  } elseif ($Ai -eq "remote") {
    try { $tags = (Invoke-WebRequest -UseBasicParsing "$OllamaUrl/api/tags" -TimeoutSec 5).Content } catch { $tags = "" }
    if ($tags -match [regex]::Escape("`"$Model`"")) { Ok "Ollama pod $OllamaUrl ma model $Model" } else { Warn "Nie widzę modelu $Model pod $OllamaUrl - uruchom tam: ollama pull $Model" }
  } else { Ok "OpenAI - nic do pobrania" }

  # ------------------------------------------------------------ 5. program
  Step "Pobieranie HomeDock ($Version)"
  $Base = if ($env:HOMEDOCK_BASE_URL) { $env:HOMEDOCK_BASE_URL } elseif ($Version -eq "latest") { "https://github.com/$Repo/releases/latest/download" } else { "https://github.com/$Repo/releases/download/$Version" }
  $tmp = Join-Path $env:TEMP "homedock-download"; Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue; New-Item -ItemType Directory $tmp | Out-Null
  foreach ($f in @("homedock-server.jar", "homedock-web.zip", "SHA256SUMS")) {
    try { Download "$Base/$f" "$tmp\$f" } catch { Fail "Nie udało się pobrać $f z $Base" }
  }
  $sums = Get-Content "$tmp\SHA256SUMS"
  foreach ($f in @("homedock-server.jar", "homedock-web.zip")) {
    $expected = ($sums | Where-Object { $_ -match "\s\*?$([regex]::Escape($f))$" } | Select-Object -First 1) -replace "\s.*$", ""
    $actual = (Get-FileHash "$tmp\$f" -Algorithm SHA256).Hash.ToLower()
    if (-not $expected -or $expected -ne $actual) { Fail "Suma kontrolna $f się nie zgadza - plik uszkodzony, spróbuj ponownie." }
  }
  Ok "Pobrano i sprawdzono sumy kontrolne"
  Move-Item "$tmp\homedock-server.jar" "$Dir\app.jar" -Force
  Remove-Item "$Dir\web" -Recurse -Force -ErrorAction SilentlyContinue
  Expand-Archive "$tmp\homedock-web.zip" "$Dir\web" -Force
  Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
  Ok "Zainstalowano w $Dir"

  # ------------------------------------------------------------ 6. uruchamianie
  Step "Uruchamianie"
  $Heap = if ((RamGb) -lt 8) { "1g" } else { "2g" }
  $javaArgs = "-Xmx$Heap -Dlogging.file.name=`"$Dir\logs\homedock.log`" -jar `"$Dir\app.jar`""
  $action = New-ScheduledTaskAction -Execute $Javaw -Argument $javaArgs -WorkingDirectory $Dir
  $trigger = New-ScheduledTaskTrigger -AtLogOn -User "$env:USERDOMAIN\$env:USERNAME"
  $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
  $Service = $false
  try {
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings -Description "HomeDock - hub domowy z asystentem AI" -Force | Out-Null
    Start-ScheduledTask -TaskName $TaskName
    $Service = $true
  } catch {
    Warn "Nie udało się utworzyć zadania startowego ($($_.Exception.Message)). Uruchamiam bez autostartu."
    Start-Process -FilePath $Javaw -ArgumentList $javaArgs -WorkingDirectory $Dir
  }

  # Polecenie "homedock" w terminalu
  $helper = @"
@echo off
setlocal
set DIR=$Dir
if "%1"=="" goto status
if /i "%1"=="start" (schtasks /run /tn $TaskName >nul && echo Uruchomiono & goto :eof)
if /i "%1"=="stop" (powershell -NoProfile -Command "Stop-ScheduledTask $TaskName; Get-CimInstance Win32_Process -Filter \"Name='javaw.exe'\" | Where-Object { `$_.CommandLine -like '*%DIR%*app.jar*' } | ForEach-Object { Stop-Process -Id `$_.ProcessId -Force }" & echo Zatrzymano & goto :eof)
if /i "%1"=="restart" (call "%~f0" stop & timeout /t 2 >nul & call "%~f0" start & goto :eof)
if /i "%1"=="logs" (powershell -NoProfile -Command "Get-Content '%DIR%\logs\homedock.log' -Tail 50 -Wait" & goto :eof)
if /i "%1"=="update" (powershell -NoProfile -Command "`$env:HOMEDOCK_DIR='%DIR%'; irm https://github.com/$Repo/releases/latest/download/install.ps1 | iex" & goto :eof)
if /i "%1"=="uninstall" (powershell -NoProfile -Command "`$env:HOMEDOCK_DIR='%DIR%'; `$env:HOMEDOCK_UNINSTALL='1'; irm https://github.com/$Repo/releases/latest/download/install.ps1 | iex" & goto :eof)
if /i "%1"=="status" goto status
echo Uzycie: homedock start^|stop^|restart^|status^|logs^|update^|uninstall
goto :eof
:status
powershell -NoProfile -Command "try { `$null = Invoke-WebRequest -UseBasicParsing http://localhost:$Port/api/v1/household/members -TimeoutSec 5; 'HomeDock dziala: http://localhost:$Port' } catch { 'HomeDock nie odpowiada'; exit 1 }"
"@
  [IO.File]::WriteAllText("$Dir\homedock.cmd", $helper, (New-Object Text.ASCIIEncoding))
  $userPath = [Environment]::GetEnvironmentVariable("Path", "User")
  if (-not ($userPath -split ";" | Where-Object { $_ -eq $Dir })) { [Environment]::SetEnvironmentVariable("Path", "$userPath;$Dir".TrimStart(";"), "User") }

  Info "Czekam, aż serwer wstanie..."
  $Up = $false
  for ($i = 0; $i -lt 90; $i++) { if ((Http "http://localhost:$Port/api/v1/household/members") -eq 200) { $Up = $true; break }; Start-Sleep 2 }
  if ($Up) {
    if ($Service) { Ok "Działa - startuje sam po zalogowaniu do Windows" } else { Ok "Działa (bez autostartu - po restarcie uruchom: homedock start)" }
  } else {
    Warn "Serwer nie odpowiedział w 3 minuty. Ostatnie linie logu:"
    Get-Content "$Dir\logs\homedock.log" -Tail 25 -ErrorAction SilentlyContinue
    Fail "HomeDock nie wystartował."
  }

  # ------------------------------------------------------------ 7. zapora
  Step "Dostęp z sieci domowej"
  $rule = Get-NetFirewallRule -DisplayName "HomeDock" -ErrorAction SilentlyContinue
  if ($rule) { Ok "Zapora przepuszcza HomeDock" }
  elseif ($Yes) { Info "Jeśli tablet nie widzi serwera, otwórz port $Port w Zaporze Windows (sieć prywatna)." }
  elseif (Confirm "Otworzyć port $Port w Zaporze Windows dla sieci prywatnej? (Windows poprosi o zgodę administratora)") {
    $cmd = "New-NetFirewallRule -DisplayName 'HomeDock' -Direction Inbound -Protocol TCP -LocalPort $Port -Action Allow -Profile Private,Domain"
    try {
      $p = Start-Process powershell -Verb RunAs -Wait -PassThru -WindowStyle Hidden -ArgumentList "-NoProfile", "-Command", $cmd
      if ($p.ExitCode -eq 0) { Ok "Otwarto port $Port" } else { Warn "Nie udało się dodać reguły zapory." }
    } catch { Warn "Pominięto - bez zgody administratora tablet może nie widzieć serwera." }
  } else { Info "Pominięto. Jeśli tablet nie połączy się z serwerem, sprawdź zaporę." }

  $Ip = LanIp
  $what = if ($Upgrade) { "zaktualizowany" } else { "zainstalowany" }
  Write-Host ""
  Write-Host "Gotowe." -ForegroundColor Green -NoNewline; Write-Host " HomeDock $what" -ForegroundColor DarkGray
  Write-Host ""
  Write-Host "  Panel w przeglądarce   " -NoNewline; Write-Host "http://${Ip}:$Port" -ForegroundColor Cyan
  Write-Host "  Aplikacja na tablet    " -NoNewline; Write-Host "https://github.com/$Repo/releases/latest" -ForegroundColor Cyan -NoNewline; Write-Host " (HomeDock.apk)" -ForegroundColor DarkGray
  Write-Host "  Adres do wpisania w aplikacji: " -NoNewline; Write-Host "${Ip}:$Port" -ForegroundColor White
  Write-Host ""
  Write-Host "  Pierwsze uruchomienie: otwórz panel, dodaj domowników i ich twarze w Ustawieniach."
  Write-Host "  homedock status | logs | restart | update | uninstall   (w nowym oknie terminala)" -ForegroundColor DarkGray
  Write-Host "  Konfiguracja: $EnvFile  ·  Baza: $Dir\data" -ForegroundColor DarkGray
  Write-Host ""
}

Install-HomeDock
