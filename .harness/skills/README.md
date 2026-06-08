# Skills 技能定义

> 本目录定义 Harness 平台的自动化技能（Skills），供 Pipeline 和 Agent 调用。
> 
> **开发纪律技能（Superpowers）** 位于 `.cursor/skills/`，详见 [.cursor/skills/](../../.cursor/skills/)。
> 两类技能的关系：`.harness/skills/` 面向 CI/CD 平台执行，`.cursor/skills/` 面向 AI 编程助手执行。

## 技能列表

| 技能名称 | 用途 | 触发方式 | 状态 |
|---------|------|----------|------|
| build-and-test | 编译并运行全部测试 | Pipeline 阶段调用 | 已定义 |
| auto-fix-style | 自动修复代码风格问题 | pre-commit hook | 待配置 |
| dependency-scan | 扫描依赖安全漏洞 | 每日定时 | 待配置 |
| deploy-login | 部署 login-module | 手动触发 / 打 tag | 待配置 |

## 技能定义模板

每个技能需在当前目录下创建 `<skill-name>.yaml` 文件：

```yaml
# .harness/skills/build-and-test.yaml

skill:
  name: build-and-test
  identifier: build_and_test
  description: Maven 编译 + 测试
  version: "1.0.0"
  type: ShellScript
  spec:
    runtime:
      type: Docker
      spec:
        image: maven:3.9-eclipse-temurin-8

    steps:
      - name: compile
        command: ./mvnw clean compile -B -q

      - name: test
        command: ./mvnw test -B

    outputs:
      - name: test_report
        type: JUnit
        path: "**/target/surefire-reports/*.xml"

    timeout: 30m
    retry: 2
```

## 常用技能示例

### 1. 代码构建与测试（build-and-test）

```yaml
skill:
  name: build-and-test
  identifier: build_and_test
  type: ShellScript
  spec:
    runtime:
      image: maven:3.9-eclipse-temurin-8
    steps:
      - name: build
        command: ./mvnw clean compile -B
      - name: test
        command: ./mvnw test -B
```

### 2. 安全扫描（dependency-scan）

```yaml
skill:
  name: dependency-scan
  identifier: dependency_scan
  type: ShellScript
  spec:
    runtime:
      image: owasp/dependency-check:latest
    steps:
      - name: scan
        command: |
          dependency-check.sh \
            --project practice \
            --scan ./**/pom.xml \
            --format JSON \
            --out /harness/dependency-report.json
    outputs:
      - name: scan_report
        type: JSON
        path: /harness/dependency-report.json
```

### 3. 自动格式化（auto-fix-style）

```yaml
skill:
  name: auto-fix-style
  identifier: auto_fix_style
  type: ShellScript
  spec:
    runtime:
      image: maven:3.9-eclipse-temurin-8
    steps:
      - name: format
        command: |
          ./mvnw spotless:apply -B
          git diff --exit-code || echo "Formatted files"
    triggers:
      - event: pre_commit
```

### 4. 部署服务（deploy-login）

```yaml
skill:
  name: deploy-login
  identifier: deploy_login
  type: ShellScript
  spec:
    runtime:
      image: alpine:latest
      spec:
        packages: [curl, openssh-client]
    steps:
      - name: upload_jar
        command: |
          scp login-module/target/*.jar deploy@${DEPLOY_HOST}:/app/
      - name: restart_service
        command: |
          ssh deploy@${DEPLOY_HOST} 'systemctl restart practice-login'
      - name: health_check
        command: |
          sleep 5
          curl -f http://${DEPLOY_HOST}:8080/actuator/health || exit 1
    requires:
      - name: DEPLOY_HOST
        description: 部署目标主机地址
      - name: SSH_KEY
        description: SSH 私钥路径
        sensitive: true
```

## 技能注册流程

1. 在 `skills/` 目录下创建 `<skill-name>.yaml` 配置文件
2. 在 Harness 平台中注册技能
3. 在 `pipeline.yaml` 中通过 `skillRef` 引用技能
4. 提交 PR 由团队评审通过后合并