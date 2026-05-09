# scala-ascend

sbt + Scala + Apache Pekko HTTP で構築した、ユーザーログイン / フレンド機能付き REST API。
ユーザーは **free / standard / premium** のプランを持ち、それぞれフレンド数の上限が
**10 / 100 / 1000** に制限される。

プランは `plans` テーブルでデータとして管理しており、新しいプランの追加や上限の変更は
**DB レコードの追加・更新だけで完結する**。

## 技術スタック

- Scala 2.13 / sbt
- Apache Pekko HTTP (Pekko Actor Typed)
- Slick + HikariCP + PostgreSQL
- Flyway (DB マイグレーション)
- circe (JSON)
- jwt-scala (JWT) / jBCrypt (パスワードハッシュ)
- PureConfig
- ScalaTest (+ H2 in PostgreSQL モードでのリポジトリ統合テスト)

## ディレクトリ構成

```
src/main/scala/com/ascend/
  Main.scala                        // ActorSystem 起動 + HTTP bind
  config/                           // PureConfig
  http/                             // ルーティング, JSON, JWT directive, ErrorHandler
  http/routes/                      // Auth / User / Plan / Friend routes
  domain/{user,plan,friend}/        // ドメインモデル
  service/                          // AuthService / PlanService / FriendService
  repository/slick/                 // Tables + UserRepo / PlanRepo / FriendRepo
  security/                         // JwtIssuer / PasswordHasher
  db/                               // Database (HikariCP + Flyway 起動)

src/main/resources/
  application.conf
  logback.xml
  db/migration/V1__init.sql

# Deployment
Dockerfile               # 2-stage build (sbt stage → JRE 21 slim)
docker-compose.yml       # ローカル開発: postgres + app
k8s/                     # Kubernetes manifests (Kustomize)
```

## ローカル開発 (Docker Compose)

PostgreSQL 16 + アプリを一発で起動できる。

```bash
docker compose up --build         # 初回ビルド + 起動
curl localhost:8080/live          # プロセス生存
curl localhost:8080/ready         # DB 疎通込み

docker compose logs -f app
docker compose down -v            # データ込みで完全リセット
```

`docker-compose.yml` 内の `APP_JWT_SECRET` / `APP_DB_PASSWORD` は **ローカル専用**。
本番では絶対に再利用しないこと (アプリが起動時に既定値を拒否する)。

## 本番 (Kubernetes)

manifests は `k8s/` 配下。詳細は [k8s/README.md](k8s/README.md)。

```bash
# 1) シークレット投入 (本番は External Secrets / Sealed Secrets を推奨)
kubectl create namespace scala-ascend
kubectl -n scala-ascend create secret generic scala-ascend-secrets \
  --from-literal=APP_JWT_SECRET="$(openssl rand -hex 32)" \
  --from-literal=APP_DB_PASSWORD="$(openssl rand -base64 24)"

# 2) イメージタグを差し替えて適用
( cd k8s && kustomize edit set image \
    ghcr.io/REPLACE_ME/scala-ascend=ghcr.io/your-org/scala-ascend:1.2.3 )
kubectl apply -k k8s/
kubectl -n scala-ascend rollout status deploy/scala-ascend
```

含まれるもの: namespace / ConfigMap / Secret テンプレ / 開発用 Postgres StatefulSet /
Deployment (`/live` `/ready` probe, readOnlyRootFilesystem, non-root, seccomp) /
Service / Ingress (TLS) / HPA (CPU 70% / mem 80%, 2..10) / PDB (minAvailable=1) /
NetworkPolicy (default-deny + 必要 egress のみ)。


## 起動方法

### 1. PostgreSQL を用意

```bash
docker run --name scala-ascend-pg \
  -e POSTGRES_USER=scala_ascend \
  -e POSTGRES_PASSWORD=changeme-strong \
  -e POSTGRES_DB=scala_ascend \
  -p 5432:5432 -d postgres:16
```

> マイグレーション V2 で `CREATE EXTENSION citext` を実行するため、DB ユーザーには
> `CREATE EXTENSION` 権限 (もしくは superuser) が必要。

### 2. 環境変数

本番起動では `APP_JWT_SECRET` (32 文字以上) と `APP_DB_PASSWORD` を必ず設定すること。
未設定 / 既定値 / 短すぎる場合は **起動時に fail-fast** する。

| 変数                              | 既定値                                              |
|-----------------------------------|-----------------------------------------------------|
| `APP_HTTP_HOST`                   | `0.0.0.0`                                           |
| `APP_HTTP_PORT`                   | `8080`                                              |
| `APP_HTTP_MAX_REQUEST_BYTES`      | `65536`                                             |
| `APP_JWT_SECRET`                  | **必須** (>= 32 文字のランダム値)                   |
| `APP_JWT_TTL_SECONDS`             | `86400`                                             |
| `APP_DB_URL`                      | `jdbc:postgresql://localhost:5432/scala_ascend`     |
| `APP_DB_USER`                     | `scala_ascend`                                      |
| `APP_DB_PASSWORD`                 | **必須** (空文字や `postgres` は拒否)               |
| `APP_DB_STATEMENT_TIMEOUT_SECONDS`| `30`                                                |
| `APP_PASSWORD_BCRYPT_COST`        | `12` (10〜14 のみ)                                  |
| `APP_PASSWORD_MIN_CODE_POINTS`    | `8`                                                 |

### 3. 起動

```bash
APP_JWT_SECRET=$(openssl rand -hex 32) \
APP_DB_PASSWORD=changeme-strong \
sbt run
```

起動時に Flyway がスキーマ作成 + プラン初期データ (free/standard/premium) を投入する。

## 監視・観測性

- **ヘルス** : `GET /live` (プロセス生存) / `GET /ready` (DB 疎通) / `GET /health` (互換)。
- **構造化監査ログ** : `audit` ロガーで `user.register`, `auth.login.success/failure`,
  `plan.change`, `friend.request/accept/reject/cancel/unfriend` を出力。
- **相関 ID** : 受信時に `X-Request-Id` を発番 (受け取れば再利用) し、レスポンスヘッダ
  と MDC `requestId` に流す。
- **アクセスログ** : `http.access` ロガーが `METHOD PATH -> STATUS (Nms)` を出力。

## テスト

```bash
sbt test
```

## イメージビルド

```bash
# Multi-stage Dockerfile を使ってアプリイメージを作成
docker build -t scala-ascend:local .

# あるいは sbt-native-packager の stage タスクだけを実行
sbt stage   # → target/universal/stage/bin/scala-ascend
```

リポジトリ層は H2 (PostgreSQL 互換モード) で実行されるので **Docker 不要**。

## API 一覧 (すべて `/api/v1` 配下、一覧系は `?limit=&offset=` でページネーション)

| Method | Path                                | 認証 | 説明                                    |
|--------|-------------------------------------|------|-----------------------------------------|
| GET    | `/health`                           | -    | ヘルスチェック                          |
| POST   | `/auth/register`                    | -    | ユーザー登録 (デフォルト free プラン)   |
| POST   | `/auth/login`                       | -    | JWT 発行                                |
| GET    | `/users/me`                         | ✓    | 自分の情報 + プラン上限 + 現フレンド数  |
| PATCH  | `/users/me/plan`                    | ✓    | プラン変更                              |
| GET    | `/plans`                            | -    | プラン一覧                              |
| POST   | `/friends/requests`                 | ✓    | フレンド申請                            |
| GET    | `/friends/requests?box=incoming`    | ✓    | 受信した pending 申請                   |
| GET    | `/friends/requests?box=outgoing`    | ✓    | 自分が出した pending 申請               |
| POST   | `/friends/requests/{id}/accept`     | ✓    | 申請承認 (両者の上限チェック)           |
| POST   | `/friends/requests/{id}/reject`     | ✓    | 申請拒否                                |
| DELETE | `/friends/requests/{id}`            | ✓    | 申請取消                                |
| GET    | `/friends`                          | ✓    | accepted フレンド一覧                   |
| DELETE | `/friends/{userId}`                 | ✓    | フレンド解除                            |

エラーレスポンスはすべて `{"error": "<CODE>", "message": "..."}` 形式。

主なエラーコード:
- `INVALID_INPUT` (400)
- `INVALID_CREDENTIALS` (401)
- `UNAUTHORIZED` (401)
- `FORBIDDEN` (403)
- `NOT_FOUND` (404)
- `EMAIL_ALREADY_USED` (409)
- `FRIENDSHIP_ALREADY_EXISTS` (409)
- `FRIEND_LIMIT_REACHED` (409) — プラン上限到達
- `INVALID_STATE_TRANSITION` (409)
- `PLAN_NOT_AVAILABLE` (400)

## curl サンプル

```bash
# 1. ユーザー A 登録 + ログイン
curl -s localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"hunter2-strong"}'

TOKEN_A=$(curl -s localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"hunter2-strong"}' \
  | jq -r .token)

# 2. ユーザー B 登録 + ログイン
curl -s localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"bob@example.com","password":"hunter2-strong"}'

TOKEN_B=$(curl -s localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"bob@example.com","password":"hunter2-strong"}' \
  | jq -r .token)

# 3. A から B へフレンド申請 (B の id を確認しておく)
curl -s localhost:8080/api/v1/users/me -H "Authorization: Bearer $TOKEN_B"
# -> {"user":{"id":2,...},"planLimits":{"maxFriends":10},"acceptedFriendsCount":0}

REQ=$(curl -s localhost:8080/api/v1/friends/requests \
  -H "Authorization: Bearer $TOKEN_A" \
  -H 'Content-Type: application/json' \
  -d '{"addresseeId":2}')
REQ_ID=$(echo "$REQ" | jq -r .id)

# 4. B が承認
curl -s -X POST "localhost:8080/api/v1/friends/requests/${REQ_ID}/accept" \
  -H "Authorization: Bearer $TOKEN_B"

# 5. プラン変更
curl -s -X PATCH localhost:8080/api/v1/users/me/plan \
  -H "Authorization: Bearer $TOKEN_A" \
  -H 'Content-Type: application/json' \
  -d '{"planCode":"standard"}'
```

## 拡張ポイント

- **新プラン追加**: `plans` テーブルに 1 行追加するだけ。コード変更不要。
- **プラン別の追加属性**: 将来 `plan_features(plan_code, feature_key, value)` テーブルを
  足せば、`max_friends` 以外の上限/フラグも DB 駆動で増やせる。
- **リフレッシュトークン / レート制限 / ブロック機能** などは現バージョンでは未実装。

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

