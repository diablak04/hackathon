# HomeDock - instalator serwera dla Windows
#
#   irm https://github.com/diablak04/hackathon/releases/latest/download/install.ps1 | iex
#
# Starter: pobiera wlasciwy instalator (install-windows.ps1) jako UTF-8 i uruchamia go.
# Ustawienia przez zmienne srodowiskowe - opis w install-windows.ps1.
& {
  $ErrorActionPreference = "Stop"
  $ProgressPreference = "SilentlyContinue"
  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
  $repo = if ($env:HOMEDOCK_REPO) { $env:HOMEDOCK_REPO } else { "diablak04/hackathon" }
  $base = if ($env:HOMEDOCK_BASE_URL) { $env:HOMEDOCK_BASE_URL }
          elseif ($env:HOMEDOCK_VERSION) { "https://github.com/$repo/releases/download/$($env:HOMEDOCK_VERSION)" }
          else { "https://github.com/$repo/releases/latest/download" }
  $file = Join-Path $env:TEMP "homedock-install-windows.ps1"
  Invoke-WebRequest -UseBasicParsing -Uri "$base/install-windows.ps1" -OutFile $file
  $code = [IO.File]::ReadAllText($file, [Text.Encoding]::UTF8)
  Remove-Item $file -ErrorAction SilentlyContinue
  & ([scriptblock]::Create($code))
}
