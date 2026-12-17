﻿# 一键验证脚本（Windows 版）：校验工具链后执行全量构建，并汇总测试结果。
# 用法：powershell -ExecutionPolicy Bypass -File .\verify.ps1

# 切到脚本所在目录，保证无论从哪里调用都作用于本仓库
Set-Location -Path $PSScriptRoot

# 1. 选择 java：优先使用 JAVA_HOME，任务书要求 JDK 21
$javaCmd = "java"
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $javaCmd = "$env:JAVA_HOME\bin\java.exe"
}

# 2. 打印 Java 版本；不是 21 时提示环境差异，但不直接中断
$javaLine = (& $javaCmd -version 2>&1 | Select-Object -First 1)
Write-Host "Java  : $javaLine"
if ($javaLine -notmatch '21') {
    Write-Host "警告: 任务书要求 JDK 21，当前版本可能使测试结果不可比。"
}

# 3. 确认 Maven 已安装
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Host "错误: 未找到 mvn，请先安装 Maven 并加入 PATH。"
    exit 1
}
Write-Host ("Maven : " + ((mvn -v) | Select-Object -First 1))

# 4. 执行清理构建：先 clean 保证不受旧产物影响，verify 会运行全部测试
Write-Host "== 执行 mvn clean verify =="
mvn -B clean verify
$buildStatus = $LASTEXITCODE

# 5. 汇总 surefire 报告：逐个读取测试套件根节点的统计属性
Write-Host "== 测试结果汇总 =="
$total = 0
$failed = 0
$errors = 0
Get-ChildItem -Recurse -Filter "TEST-*.xml" |
    Where-Object { $_.FullName -match 'surefire-reports' } |
    ForEach-Object {
        [xml]$doc = Get-Content $_.FullName
        $suite = $doc.testsuite
        Write-Host ("{0,-62} 用例 {1} 失败 {2} 错误 {3}" -f $suite.name, $suite.tests, $suite.failures, $suite.errors)
        $total += [int]$suite.tests
        $failed += [int]$suite.failures
        $errors += [int]$suite.errors
    }
Write-Host "----------------------------------------"
Write-Host "合计: 用例 $total, 失败 $failed, 错误 $errors"

# 6. 用构建状态作为退出码，便于流水线或其他脚本判断成败
if ($buildStatus -ne 0) {
    Write-Host "构建未通过。"
    exit $buildStatus
}
Write-Host "构建通过。"
