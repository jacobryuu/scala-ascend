# Kubernetes manifests

本ディレクトリは scala-ascend を Kubernetes 上で動かすための manifests です。
Plain manifests + Kustomization で構成しており、Helm 等への置き換えも容易です。

## 構成

| File | 役割 |
|------|------|
| `00-namespace.yaml`        | namespace `scala-ascend` |
| `10-configmap.yaml`        | 非機密の環境変数 |
| `11-secret.example.yaml`   | **テンプレ**。実値は External Secrets / Sealed Secrets で注入 |
| `20-postgres.yaml`         | 開発・検証用の StatefulSet Postgres (本番はマネージド DB 推奨) |
| `30-deployment.yaml`       | API Deployment + Service。`/live` `/ready` を probe |
| `40-hpa-pdb.yaml`          | HPA (CPU 70% / mem 80%, 2..10 replicas) と PDB (minAvailable=1) |
| `50-networkpolicy.yaml`    | default-deny + API↔Postgres と DNS のみ許可 |
| `60-ingress.yaml`          | NGINX Ingress + TLS (`api.example.com` をクラスタに合わせて修正) |
| `kustomization.yaml`       | 上記をまとめる Kustomize |

## デプロイ手順

```bash
# 1) シークレットを差し替える (例: 開発クラスタ)
kubectl create namespace scala-ascend
kubectl -n scala-ascend create secret generic scala-ascend-secrets \
  --from-literal=APP_JWT_SECRET="$(openssl rand -hex 32)" \
  --from-literal=APP_DB_PASSWORD="$(openssl rand -base64 24)"

# 2) イメージタグを差し替える
( cd k8s && kustomize edit set image \
    ghcr.io/REPLACE_ME/scala-ascend=ghcr.io/your-org/scala-ascend:1.2.3 )

# 3) 適用 (11-secret.example.yaml は本番では除外)
kubectl apply -k k8s/

# 4) 動作確認
kubectl -n scala-ascend rollout status deploy/scala-ascend
kubectl -n scala-ascend port-forward svc/scala-ascend 8080:80
curl localhost:8080/live
curl localhost:8080/ready
```

## 本番運用上の注意

- **DB**: `20-postgres.yaml` は dev 用。RDS / Cloud SQL / CNPG 等を使う場合は削除し、
  `10-configmap.yaml` の `APP_DB_URL` を外部エンドポイントに向ける。
- **Secrets**: `11-secret.example.yaml` は **必ず**置換。Sealed Secrets / External
  Secrets / SOPS など、リポジトリに平文を残さない仕組みで管理する。
- **Migration**: アプリ起動時に Flyway が migrate を実行する。複数 replica 同時
  rollout でも Flyway の `pg_advisory_lock` で安全。
- **CITEXT 拡張**: V2 マイグレーションで `CREATE EXTENSION IF NOT EXISTS citext`
  を実行するため、DB ユーザーに権限が必要。マネージド DB ではプロビジョニング時に
  superuser で先に作成しておくと無難。
- **Probe 戦略**: `/live` はプロセス生存のみ、`/ready` は DB 疎通を確認。DB 障害時に
  `/ready` が落ちて新規トラフィックを切り離す一方、`/live` は通り続けるので不要な
  pod 再起動ループを防ぐ。
- **Resources**: JVM `MaxRAMPercentage=75` を環境変数で渡しているため、Pod の
  `resources.limits.memory` を変えれば JVM ヒープも追従する。
- **NetworkPolicy**: クラスタが NetworkPolicy 対応 CNI (Calico, Cilium 等) を
  使っている前提。未対応の場合 `50-networkpolicy.yaml` は無視される。
