#!/usr/bin/env bash
# EC2へソースを同期し、EC2上でビルドしてECRへpushするスクリプト
set -Eeuo pipefail

AWS_REGION="${AWS_REGION:-ap-northeast-1}"
PROJECT_NAME="${PROJECT_NAME:-eats-team-dev}"
SERVICES_RAW="${SERVICES:-}"
# SSH config のエントリ名をそのまま使う（ProxyCommand/User/Port は ~/.ssh/config に委ねる）
EC2_HOST="${EC2_HOST:-awsnttd}"
EC2_WORKDIR="${EC2_WORKDIR:-/tmp/ecr-push-${PROJECT_NAME}}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REMOTE_WORKDIR="${EC2_WORKDIR}/${PROJECT_NAME}"

export BUILDX_NO_DEFAULT_ATTESTATIONS=1

if [[ -z "${SERVICES_RAW}" ]]; then
  echo "ERROR: pushするサービスを SERVICES 環境変数で指定してください。" >&2
  echo "例: SERVICES='restaurant-app' ./ecr-push.sh" >&2
  exit 1
fi

read -r -a SERVICE_LIST <<< "${SERVICES_RAW}"

SSH_OPTS=(
  -o StrictHostKeyChecking=accept-new
  -o ConnectTimeout=30
)

ensure_not_local_sudo() {
  if [[ "${EUID}" -eq 0 && -n "${SUDO_USER:-}" ]]; then
    echo "ERROR: このスクリプトはローカルで sudo 実行しないでください。" >&2
    echo "理由: SSH 鍵/agent/設定(~/.ssh/config)が root 側に切り替わり、認証失敗しやすくなります。" >&2
    echo "実行例: SERVICES='delivery-selection' PROJECT_NAME='${PROJECT_NAME}' ./ecr-push.sh" >&2
    exit 1
  fi
}

preflight_ssh() {
  echo "=== SSH preflight (${EC2_HOST}) ==="

  if ! ssh -G "${EC2_HOST}" >/dev/null 2>&1; then
    echo "ERROR: SSH host '${EC2_HOST}' を解決できません。" >&2
    echo "~/.ssh/config の Host 定義、または名前解決設定を確認してください。" >&2
    exit 1
  fi

  if ! ssh -o BatchMode=yes "${SSH_OPTS[@]}" "${EC2_HOST}" "echo '[preflight] ssh ok'" >/dev/null 2>&1; then
    echo "ERROR: SSH 接続に失敗しました: ${EC2_HOST}" >&2
    echo "接続先疎通、鍵、~/.ssh/config の User/ProxyCommand/Port を確認してください。" >&2
    if [[ "${EUID}" -eq 0 ]]; then
      echo "補足: root 実行中です。通常ユーザーでの実行を推奨します。" >&2
    fi
    exit 1
  fi
}

sync_source_to_ec2() {
  local remote_dir_q
  remote_dir_q="$(printf '%q' "${REMOTE_WORKDIR}")"

  echo "=== EC2上の作業ディレクトリを初期化 ==="
  ssh "${SSH_OPTS[@]}" "${EC2_HOST}" \
    "sudo rm -rf ${remote_dir_q} && sudo mkdir -p ${remote_dir_q} && sudo chown \$(id -un):\$(id -gn) ${remote_dir_q}"

  echo "=== ソースをEC2へ同期 ==="
  tar \
    -C "${SCRIPT_DIR}" \
    --exclude='./target' \
    --exclude='./*/target' \
    --exclude='./.git' \
    -cf - . |
    ssh "${SSH_OPTS[@]}" "${EC2_HOST}" \
      "tar -C ${remote_dir_q} -xf -"
}

deploy_on_ec2() {
  local remote_workdir_q
  local aws_region_q
  local project_name_q
  local services_raw_q

  remote_workdir_q="$(printf '%q' "${REMOTE_WORKDIR}")"
  aws_region_q="$(printf '%q' "${AWS_REGION}")"
  project_name_q="$(printf '%q' "${PROJECT_NAME}")"
  services_raw_q="$(printf '%q' "${SERVICES_RAW}")"

  ssh "${SSH_OPTS[@]}" "${EC2_HOST}" \
    "REMOTE_WORKDIR=${remote_workdir_q} AWS_REGION=${aws_region_q} PROJECT_NAME=${project_name_q} SERVICES_RAW=${services_raw_q} sudo -E bash -s" <<'REMOTE_SCRIPT'
set -Eeuo pipefail

read -r -a SERVICE_LIST <<< "${SERVICES_RAW}"

to_cfn_key() {
  local service="$1"
  local part
  local result=""

  IFS='-' read -r -a parts <<< "${service}"

  for part in "${parts[@]}"; do
    result+="${part^}"
  done

  printf '%sImage' "${result}"
}

ecr_login() {
  aws ecr get-login-password --region "${AWS_REGION}" |
    docker login \
      --username AWS \
      --password-stdin "${ECR_BASE}"
}

build_and_push() {
  local service="$1"
  local image_uri="$2"
  local service_dir="$3"
  local attempt

  for attempt in 1 2 3; do
    if docker buildx build \
      --platform linux/amd64 \
      --provenance=false \
      --sbom=false \
      --push \
      --tag "${image_uri}" \
      "${service_dir}"; then
      return 0
    fi

    if [[ "${attempt}" -eq 3 ]]; then
      echo "[${service}] build/push failed after 3 attempts" >&2
      return 1
    fi

    echo "[${service}] build/push failed (${attempt}/3). Retrying..."
    sleep $((attempt * 5))
    ecr_login
  done
}

echo "=== [remote] preflight ==="
command -v aws >/dev/null
docker info >/dev/null

AWS_ACCOUNT_ID="$(
  aws sts get-caller-identity \
    --query Account \
    --output text
)"
ECR_BASE="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

export BUILDX_NO_DEFAULT_ATTESTATIONS=1

echo "=== [remote] ECR login ==="
ecr_login

for SERVICE in "${SERVICE_LIST[@]}"; do
  SERVICE_DIR="${REMOTE_WORKDIR}/${SERVICE}"
  IMAGE_URI="${ECR_BASE}/${PROJECT_NAME}/${SERVICE}:latest"

  if [[ ! -d "${SERVICE_DIR}" ]]; then
    echo "Service directory not found: ${SERVICE_DIR}" >&2
    exit 1
  fi

  echo
  echo "=== [${SERVICE}] mvn package ==="

  if [[ -x "${SERVICE_DIR}/mvnw" ]]; then
    (
      cd "${SERVICE_DIR}"
      ./mvnw package -DskipTests -q
    )
  else
    (
      cd "${SERVICE_DIR}"
      mvn package -DskipTests -q
    )
  fi

  echo "=== [${SERVICE}] docker buildx build --push: ${IMAGE_URI} ==="
  build_and_push "${SERVICE}" "${IMAGE_URI}" "${SERVICE_DIR}"

  echo "[${SERVICE}] done: ${IMAGE_URI}"
done

echo
echo "=== 全サービスのデプロイと ECR push が完了しました ==="
echo "parameters.jsonの各Imageパラメータ:"

for SERVICE in "${SERVICE_LIST[@]}"; do
  IMAGE_URI="${ECR_BASE}/${PROJECT_NAME}/${SERVICE}:latest"
  KEY="$(to_cfn_key "${SERVICE}")"
  echo "  ${KEY}: ${IMAGE_URI}"
done
REMOTE_SCRIPT
}

echo "=== EC2へソース同期とデプロイを開始 ==="
ensure_not_local_sudo
preflight_ssh
sync_source_to_ec2
deploy_on_ec2