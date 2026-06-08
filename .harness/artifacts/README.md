# Artifacts 制品管理

> 本目录存放构建产物的元信息、版本记录与发布说明。

## 制品列表

| 制品名称 | 类型 | 来源模块 | 路径 |
|---------|------|---------|------|
| login-module.jar | JAR | login-module | `login-module/target/login-module-*.jar` |

## 版本记录模板

每次发布时，在此目录下创建 `<version>.md` 文件：

```markdown
# v1.0.0 - 2026-06-08

## 变更概述
- 实现用户注册登录功能
- 完善 CI/CD 流水线

## 新增功能
- POST /api/auth/register - 用户注册
- POST /api/auth/login - 用户登录
- SHA-256 密码加密

## 修复问题
- UserDao.save() 修复 H2 多自增键兼容问题

## 制品信息
| 模块 | 文件 | MD5 |
|------|------|-----|
| login-module | login-module-1.0.0.jar | (构建后填入) |

## 部署检查清单
- [ ] 数据库 schema.sql 已执行
- [ ] application.yml 生产配置已更新
- [ ] 健康检查接口返回正常
```

## 制品上传

```bash
# 构建
./mvnw clean package -DskipTests

# 获取制品 MD5
md5sum login-module/target/*.jar

# 上传到制品仓库（示例）
# curl -X PUT -T login-module/target/*.jar https://artifacts.example.com/practice/
```