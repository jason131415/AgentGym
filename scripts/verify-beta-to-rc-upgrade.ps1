# AgentGym Beta -> RC 真实覆盖升级验收（P5-01A §17-§27）
# 用法：pwsh -File scripts/verify-beta-to-rc-upgrade.ps1 -Device emulator-5556 -RcDebugApk <path>
# 流程：
#   1. git worktree add --detach <temp> 0a910b6...（临时目录默认 <root>/build/upgrade-worktrees，gitignored）
#   2. 在旧 worktree 构建真实 0.2.0-beta.1 debug APK + androidTest APK
#   3. apksigner 比对旧 Beta 与 RC debug APK 签名证书 SHA-256（必须一致，禁止卸载绕过）
#   4. 安装旧 Beta -> 运行 BetaCriticalPathUiTest#dataSurvivesAppRestartAndThemeStaysPersistent 建立代表性数据
#   5. pull beta-before.db 验证 user_version=6 + seed 数据；记录 DataStore SHA-256
#   6. adb install -r RC debug APK（必须 Success；禁止 uninstall / pm clear）
#   7. 关闭网络启动 -> pull beta-after.db 验证 user_version=8 + Full Course counts + 用户数据保留 + DataStore SHA 不变
#   8. force-stop -> 重启 -> 再验证
#   9. 清理 worktree；输出 evidence 摘要到 <EvidenceDir>
# 任何一步失败：exit 1（跨平台：PS 5.1 / pwsh）

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string] $Device,
    [Parameter(Mandatory = $true)] [string] $RcDebugApk,
    [string] $OldCommit = '0a910b608215bdd3237b6df7a8bf1e1e20cf97b3',
    [string] $WorktreeBase = '',
    [string] $EvidenceDir = '',
    [string] $SeedTest = 'com.jason.agentgym.BetaCriticalPathUiTest#dataSurvivesAppRestartAndThemeStaysPersistent'
)

# 注意：PS 5.1 下原生命令 stderr（如 git 进度、adb 日志）会成为 ErrorRecord，
# 不能使用 $ErrorActionPreference='Stop'（会抛终止错误）；失败检测全部走
# 显式 $LASTEXITCODE / 输出断言（Die）。
$ErrorActionPreference = 'Continue'
$root = [System.IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot))
if (-not $WorktreeBase) { $WorktreeBase = [System.IO.Path]::Combine($root, 'build', 'upgrade-worktrees') }
if (-not $EvidenceDir)  { $EvidenceDir  = [System.IO.Path]::Combine($root, 'build', 'upgrade-evidence', $Device) }
$worktree = [System.IO.Path]::Combine($WorktreeBase, 'beta-0.2.0')
$script:step = ''

function Die([string] $msg) {
    Write-Host ("FATAL @ " + $script:step + ": " + $msg) -ForegroundColor Red
    exit 1
}

function Resolve-SdkDir {
    foreach ($envName in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
        $v = [Environment]::GetEnvironmentVariable($envName)
        if ($v -and (Test-Path -LiteralPath $v)) { return $v }
    }
    $lp = [System.IO.Path]::Combine($root, 'local.properties')
    if (Test-Path -LiteralPath $lp) {
        foreach ($line in (Get-Content -LiteralPath $lp)) {
            if ($line -match '^sdk\.dir=(.+)$') {
                $v = $Matches[1] -replace '\\\\', '\' -replace '\\:', ':'
                if (Test-Path -LiteralPath $v) { return $v }
            }
        }
    }
    return $null
}

$sdk = Resolve-SdkDir
if (-not $sdk) { Die '无法定位 Android SDK' }
$adb = [System.IO.Path]::Combine($sdk, 'platform-tools', 'adb.exe')
if (-not (Test-Path -LiteralPath $adb)) { $adb = [System.IO.Path]::Combine($sdk, 'platform-tools', 'adb') }
if (-not (Test-Path -LiteralPath $adb)) { Die "adb 不存在: $adb" }
$apksigner = $null
$bt = [System.IO.Path]::Combine($sdk, 'build-tools')
foreach ($d in (Get-ChildItem -LiteralPath $bt -Directory | Sort-Object Name -Descending)) {
    $p = [System.IO.Path]::Combine($d.FullName, 'apksigner.bat')
    $p2 = [System.IO.Path]::Combine($d.FullName, 'apksigner')
    if (Test-Path -LiteralPath $p) { $apksigner = $p; break }
    if (Test-Path -LiteralPath $p2) { $apksigner = $p2; break }
}
if (-not $apksigner) { Die 'apksigner 不存在' }

if (-not (Test-Path -LiteralPath $RcDebugApk)) { Die "RC debug APK 不存在: $RcDebugApk" }
$py = 'python'
if (-not (Get-Command python -ErrorAction SilentlyContinue)) { $py = 'py' }
$checkScript = [System.IO.Path]::Combine($root, 'scripts', 'check_upgrade_db.py')

New-Item -ItemType Directory -Force -Path $EvidenceDir | Out-Null
$summary = @()

function Run([string] $cmd, [string] $label) {
    Write-Host ("[$label] $cmd")
    $out = & ([ScriptBlock]::Create($cmd)) 2>&1
    $code = $LASTEXITCODE
    if ($code -ne 0) {
        Write-Host ($out | Out-String) -ForegroundColor Yellow
        Die "$label 失败 (exit $code)"
    }
    return $out
}

# 二进制拉取（run-as cat -> 本地文件；跨平台字节流，不经过文本编码）
# Room 默认 WAL 模式：必须同时拉取 -wal / -shm，否则主 db 文件缺少未 checkpoint 的写入；
# sqlite3 / python sqlite3 打开时自动回放同一目录下的 -wal。
function Pull-AppDb([string] $device, [string] $outBase) {
    foreach ($suffix in @('', '-wal', '-shm')) {
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = $adb
        $psi.Arguments = "-s $device exec-out run-as com.jason.agentgym cat databases/agentgym.db$suffix"
        $psi.RedirectStandardOutput = $true
        $psi.UseShellExecute = $false
        $psi.CreateNoWindow = $true
        $p = [System.Diagnostics.Process]::Start($psi)
        $fs = [System.IO.File]::Open("$outBase$suffix", [System.IO.FileMode]::Create)
        try { $p.StandardOutput.BaseStream.CopyTo($fs) } finally { $fs.Close() }
        $p.WaitForExit()
        if ($p.ExitCode -ne 0) { Die "pull agentgym.db$suffix 失败" }
    }
}

function Pull-AppFile([string] $device, [string] $appPath, [string] $outFile) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $adb
    $psi.Arguments = "-s $device exec-out run-as com.jason.agentgym cat $appPath"
    $psi.RedirectStandardOutput = $true
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $p = [System.Diagnostics.Process]::Start($psi)
    $fs = [System.IO.File]::Open($outFile, [System.IO.FileMode]::Create)
    try { $p.StandardOutput.BaseStream.CopyTo($fs) } finally { $fs.Close() }
    $p.WaitForExit()
    if ($p.ExitCode -ne 0) { Die "pull $appPath 失败" }
}

# 网络控制：部分模拟器（API24）上 `svc wifi disable` 会触发 wifi 服务重启并把
# adb shell 一并 SIGKILL（exit 137），因此改用 settings 直写 + 状态验证。
function Set-NetworkOff {
    & $adb -s $Device shell "settings put global airplane_mode_on 1" 2>$null | Out-Null
    & $adb -s $Device shell "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true" 2>$null | Out-Null
    & $adb -s $Device shell "settings put global wifi_on 0" 2>$null | Out-Null
    & $adb -s $Device shell "settings put global mobile_data 0" 2>$null | Out-Null
    Start-Sleep -Seconds 3
    $wifi = (& $adb -s $Device shell settings get global wifi_on 2>$null | Out-String).Trim()
    $mobile = (& $adb -s $Device shell settings get global mobile_data 2>$null | Out-String).Trim()
    Write-Host "network off: wifi_on=$wifi mobile_data=$mobile"
    if ($wifi -ne '0' -or $mobile -ne '0') { Die '网络关闭未生效（wifi/mobile 未为 0）' }
}

function Set-NetworkOn {
    & $adb -s $Device shell "settings put global wifi_on 1" 2>$null | Out-Null
    & $adb -s $Device shell "settings put global mobile_data 1" 2>$null | Out-Null
    & $adb -s $Device shell "settings put global airplane_mode_on 0" 2>$null | Out-Null
    & $adb -s $Device shell "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false" 2>$null | Out-Null
}

# 1. worktree（若目录残留但 git 未注册，先安全删除再新建）
$script:step = 'worktree-add'
if (Test-Path -LiteralPath $worktree) {
    $registered = git -C $root worktree list 2>$null | Select-String -Pattern ([regex]::Escape($worktree))
    if (-not $registered) {
        Write-Host "removing stale worktree dir: $worktree"
        cmd /c ("rmdir /s /q `"" + $worktree + "`"") 2>$null | Out-Null
    } else {
        Die "worktree 已注册且存在: $worktree（请先清理）"
    }
}
Run "git -C `"$root`" worktree add --detach `"$worktree`" $OldCommit" 'worktree add'
if (Test-Path -LiteralPath ([System.IO.Path]::Combine($root, 'local.properties'))) {
    Copy-Item -LiteralPath ([System.IO.Path]::Combine($root, 'local.properties')) -Destination ([System.IO.Path]::Combine($worktree, 'local.properties')) -Force
}

try {
    # 2. 旧 Beta 构建
    $script:step = 'old-beta-build'
    $gradlew = [System.IO.Path]::Combine($worktree, 'gradlew.bat')
    if (-not (Test-Path -LiteralPath $gradlew)) { $gradlew = [System.IO.Path]::Combine($worktree, 'gradlew') }
    Run "Set-Location `"$worktree`"; `$env:ANDROID_HOME=`"$sdk`"; & `"$gradlew`" clean" 'old clean'
    Run "Set-Location `"$worktree`"; `$env:ANDROID_HOME=`"$sdk`"; & `"$gradlew`" assembleDebug" 'old assembleDebug'
    Run "Set-Location `"$worktree`"; `$env:ANDROID_HOME=`"$sdk`"; & `"$gradlew`" assembleDebugAndroidTest" 'old assembleDebugAndroidTest'

    $oldDebug = [System.IO.Path]::Combine($worktree, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk')
    $oldTest = [System.IO.Path]::Combine($worktree, 'app', 'build', 'outputs', 'apk', 'androidTest', 'debug', 'app-debug-androidTest.apk')
    if (-not (Test-Path -LiteralPath $oldDebug)) { Die "旧 Beta debug APK 未生成: $oldDebug" }
    if (-not (Test-Path -LiteralPath $oldTest)) { Die "旧 Beta test APK 未生成: $oldTest" }
    $summary += ("old beta APK size: " + (Get-Item -LiteralPath $oldDebug).Length + " bytes")

    # 3. 签名比对
    $script:step = 'signing-compare'
    $oldCerts = & $apksigner verify --print-certs $oldDebug 2>&1
    $rcCerts = & $apksigner verify --print-certs $RcDebugApk 2>&1
    $oldDigest = ($oldCerts | Select-String -Pattern 'SHA-256 digest' | Select-Object -First 1).ToString().Trim()
    $rcDigest = ($rcCerts | Select-String -Pattern 'SHA-256 digest' | Select-Object -First 1).ToString().Trim()
    Write-Host "old beta cert : $oldDigest"
    Write-Host "rc debug cert : $rcDigest"
    if ($oldDigest -ne $rcDigest) { Die '签名证书 SHA-256 不一致：禁止 uninstall 绕过，升级验收 FAIL' }
    $summary += ("signing cert match: " + $oldDigest)

    # 4. 安装旧 Beta + 旧 test APK + seed
    $script:step = 'install-old-beta'
    $out = & $adb -s $Device install -r $oldDebug 2>&1
    Write-Host ($out | Out-String)
    if (($out -join ' ') -notmatch 'Success') { Die '旧 Beta 安装失败' }
    $script:step = 'install-old-test-apk'
    $out = & $adb -s $Device install -r $oldTest 2>&1
    Write-Host ($out | Out-String)
    if (($out -join ' ') -notmatch 'Success') { Die '旧 Beta test APK 安装失败' }
    # 显式清空旧 Beta 应用数据（Fresh Install 语义）：am instrument 手动调用时
    # clearPackageData=perTest 可能不生效，导致上一次 seed 数据残留、UNIQUE 冲突。
    # 这是 seed 之前的确定性清空，不是卸载绕过；后续升级仍是真实 adb install -r。
    $script:step = 'clear-old-data'
    $out = & $adb -s $Device shell pm clear com.jason.agentgym 2>&1
    Write-Host ($out | Out-String)
    if (($out -join ' ') -notmatch 'Success') { Die 'pm clear 失败（无法建立干净 seed 状态）' }
    $script:step = 'seed-test'
    $out = & $adb -s $Device shell am instrument -w -e class $SeedTest com.jason.agentgym.test/androidx.test.runner.AndroidJUnitRunner 2>&1
    Write-Host ($out | Select-Object -Last 10 | Out-String)
    if (($out -join ' ') -notmatch 'OK \(1 test\)') { Die 'seed 测试未通过' }
    $summary += 'seed test OK (BetaCriticalPathUiTest#dataSurvivesAppRestartAndThemeStaysPersistent)'

    # 5. pull before DB + DataStore
    $script:step = 'pull-before'
    $beforeDb = [System.IO.Path]::Combine($EvidenceDir, 'beta-before.db')
    $beforeDs = [System.IO.Path]::Combine($EvidenceDir, 'agentgym_preferences.preferences_pb')
    Pull-AppDb $Device $beforeDb
    Pull-AppFile $Device 'files/datastore/agentgym_preferences.preferences_pb' $beforeDs
    if ((Get-Item -LiteralPath $beforeDb).Length -eq 0) { Die 'beta-before.db 为空' }
    $beforeDsHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $beforeDs).Hash.ToLowerInvariant()
    $summary += ("DataStore before sha256: " + $beforeDsHash)
    $script:step = 'check-before-db'
    Run "& `"$py`" `"$checkScript`" --db `"$beforeDb`" --stage before" 'check before DB'

    # 6. install -r RC
    $script:step = 'install-rc'
    $out = & $adb -s $Device install -r $RcDebugApk 2>&1
    Write-Host ($out | Out-String)
    if (($out -join ' ') -notmatch 'Success') { Die 'RC install -r 失败' }
    $summary += 'RC install -r = Success (no uninstall)'

    # 7. 关闭网络启动 -> 轮询等待 v8 -> 验证
    $script:step = 'launch-offline'
    Set-NetworkOff
    Run "& `"$adb`" -s $Device shell am start -n com.jason.agentgym/.MainActivity" 'launch RC'

    $script:step = 'pull-after'
    $afterDb = [System.IO.Path]::Combine($EvidenceDir, 'beta-after.db')
    $afterDs = [System.IO.Path]::Combine($EvidenceDir, 'agentgym_preferences.after.preferences_pb')
    $ready = $false
    for ($i = 0; $i -lt 10; $i++) {
        Start-Sleep -Seconds 10
        Pull-AppDb $Device $afterDb
        $ver = & $py -c "import sqlite3,sys; print(sqlite3.connect(r'$afterDb').execute('PRAGMA user_version').fetchone()[0])" 2>$null
        if ($ver -eq '8') { $ready = $true; break }
        Write-Host "waiting for user_version=8 (attempt $i): $ver"
    }
    if (-not $ready) { Die '升级后 user_version 未达到 8（内容导入未完成）' }
    Pull-AppFile $Device 'files/datastore/agentgym_preferences.preferences_pb' $afterDs
    $afterDsHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $afterDs).Hash.ToLowerInvariant()
    $summary += ("DataStore after sha256: " + $afterDsHash)
    if ($afterDsHash -ne $beforeDsHash) { Die "DataStore SHA 变化：$beforeDsHash -> $afterDsHash（主题未保留）" }
    $summary += 'DataStore/theme preserved (SHA-256 identical)'
    $script:step = 'check-after-db'
    Run "& `"$py`" `"$checkScript`" --db `"$afterDb`" --stage after" 'check after DB'

    # 8. force-stop -> 重启 -> 再验证
    $script:step = 'force-stop'
    Run "& `"$adb`" -s $Device shell am force-stop com.jason.agentgym" 'force-stop'
    Run "& `"$adb`" -s $Device shell am start -n com.jason.agentgym/.MainActivity" 'relaunch'
    Start-Sleep -Seconds 20
    $script:step = 'pull-after-restart'
    $afterRestartDb = [System.IO.Path]::Combine($EvidenceDir, 'beta-after-restart.db')
    Pull-AppDb $Device $afterRestartDb
    $script:step = 'check-after-restart-db'
    Run "& `"$py`" `"$checkScript`" --db `"$afterRestartDb`" --stage after" 'check after restart DB'
    $summary += 'force-stop / restart: DB v8 + Full Course + user data + theme preserved'

    # 恢复网络
    Set-NetworkOn

    $summary | Set-Content -LiteralPath ([System.IO.Path]::Combine($EvidenceDir, 'upgrade-summary.txt')) -Encoding utf8
    Write-Host "===== upgrade verification PASS: $Device =====" -ForegroundColor Green
}
finally {
    # 9. 清理 worktree + 恢复网络（异常路径也恢复）
    $script:step = 'worktree-cleanup'
    if (Test-Path -LiteralPath $worktree) {
        git -C $root worktree remove --force $worktree 2>$null | Out-Null
        if (Test-Path -LiteralPath $worktree) {
            cmd /c ("rmdir /s /q `"" + $worktree + "`"") 2>$null | Out-Null
        }
    }
    Set-NetworkOn
}
exit 0
