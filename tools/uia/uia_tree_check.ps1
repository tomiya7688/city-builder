# Windows で UIA の木を確かめる。状態ファイルを作り、プロバイダを起動し、確認用クライアントで子要素を読み、期待する名前が出るかを見る
# 引数: なし。終了コード: 0 は確かめられた、1 は期待する要素が見つからなかった
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$uia = Join-Path $root 'windows-uia'

# ビルドしてから、作られた実行ファイルを直接起動する（dotnet run だと、窓を持つ子プロセスの番号が変わるため）
& dotnet build (Join-Path $uia 'Provider/Provider.csproj') -c Release --nologo -v quiet
& dotnet build (Join-Path $uia 'Probe/Probe.csproj') -c Release --nologo -v quiet
$providerExe = Join-Path $uia 'Provider/bin/Release/net8.0-windows/CityBuilder.Uia.exe'
$probeExe = Join-Path $uia 'Probe/bin/Release/net8.0-windows/CityBuilder.UiaProbe.exe'

$state = Join-Path $env:TEMP 'city-builder-uia-state.json'
$json = '{"clock":"12:00","guide":"案内","input":"","result":"","roads":0,"plots":0,"buildings":0,"elements":[{"role":"text","name":"HUDの行","x":10,"y":20,"width":100,"height":30},{"role":"edit","name":"入力欄","x":0,"y":0,"width":0,"height":0}]}'
Set-Content -Path $state -Value $json -Encoding UTF8

$provider = Start-Process -FilePath $providerExe -ArgumentList @($state) -PassThru
try {
    $probeOut = & $probeExe $provider.Id 2>&1
    $probeOut | ForEach-Object { Write-Output $_ }
    # 名前だけでなく、状態ファイルの幅と高さ（100x30）が UIA の矩形に出ていることも確かめる
    $ok = ($probeOut | Select-String -SimpleMatch 'child=HUDの行|ControlType.Text|100x30') -and ($probeOut | Select-String -SimpleMatch 'child=入力欄') -and ($probeOut | Select-String -SimpleMatch 'focus=入力欄|True') -and ($probeOut | Select-String -SimpleMatch 'inside=HUDの行|True')
    if ($ok) { Write-Output 'UIA 木の確認: 成功'; exit 0 }
    Write-Output 'UIA 木の確認: 期待する子要素が見つからない'
    exit 1
}
finally {
    if (-not $provider.HasExited) { Stop-Process -Id $provider.Id -Force }
}
