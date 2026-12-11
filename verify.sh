#!/usr/bin/env sh
# 一键验证脚本：核对工具链版本，执行全量构建与测试，并汇总各模块测试结果。
# 用法：在仓库根目录执行 sh verify.sh

set -u
# 切到脚本所在目录，保证无论从哪里调用都作用于本仓库
cd "$(dirname "$0")" || exit 1

# 1. 选择 java 命令：优先使用 JAVA_HOME，任务书要求 JDK 21
JAVA_BIN="java"
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA_BIN="$JAVA_HOME/bin/java"
fi

# 2. 打印 Java 版本；不是 21 时给出提示而不是直接失败，便于排查环境
JAVA_LINE=$("$JAVA_BIN" -version 2>&1 | head -n 1)
echo "Java  : $JAVA_LINE"
case "$JAVA_LINE" in
    *\"21*) ;;
    *) echo "警告: 任务书要求 JDK 21，当前版本可能使测试结果不可比。" ;;
esac

# 3. 确认 Maven 已安装
if ! command -v mvn >/dev/null 2>&1; then
    echo "错误: 未找到 mvn，请先安装 Maven 并加入 PATH。"
    exit 1
fi
echo "Maven : $(mvn -v | head -n 1)"

# 4. 执行清理构建：先 clean 保证不受旧产物影响，verify 会运行全部测试
echo "== 执行 mvn clean verify =="
mvn -B clean verify
BUILD_STATUS=$?

# 5. 汇总 surefire 报告：逐个读取测试套件根节点的统计属性
echo "== 测试结果汇总 =="
TOTAL=0
FAILED=0
ERRORS=0
for REPORT in $(find . -path '*/surefire-reports/TEST-*.xml'); do
    ATTRS=$(grep -m 1 '<testsuite ' "$REPORT")
    T=$(echo "$ATTRS" | sed -n 's/.* tests="\([0-9]*\)".*/\1/p')
    F=$(echo "$ATTRS" | sed -n 's/.* failures="\([0-9]*\)".*/\1/p')
    E=$(echo "$ATTRS" | sed -n 's/.* errors="\([0-9]*\)".*/\1/p')
    NAME=$(basename "$REPORT" .xml | sed 's/^TEST-//')
    printf '%-62s 用例 %s 失败 %s 错误 %s\n' "$NAME" "$T" "$F" "$E"
    TOTAL=$((TOTAL + ${T:-0}))
    FAILED=$((FAILED + ${F:-0}))
    ERRORS=$((ERRORS + ${E:-0}))
done
echo "----------------------------------------"
echo "合计: 用例 $TOTAL, 失败 $FAILED, 错误 $ERRORS"

# 6. 用构建状态作为退出码，便于流水线或其他脚本判断成败
if [ "$BUILD_STATUS" -ne 0 ]; then
    echo "构建未通过。"
    exit "$BUILD_STATUS"
fi
echo "构建通过。"
