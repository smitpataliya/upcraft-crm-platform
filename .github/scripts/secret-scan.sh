#!/usr/bin/env bash
# Secret scan (Phase 0 acceptance AC-16, carry-over step BP-6). Plain shell, no third-party scanner.
#
# It checks every tracked file (or the files given as arguments, which is how the scan is tested) for:
#   1. file names that must never be tracked: env files other than .env.example, key material, production
#      config, credential stores;
#   2. well-known secret formats (private key blocks, AWS, GitHub, Slack and Google keys, signed JWTs);
#   3. in configuration files only (properties, yaml, json, xml, toml, conf, ini, compose and Docker files):
#      a name that says password, secret, token or key followed by a literal value of 12 or more characters.
#      A placeholder such as ${CRM_JWT_SECRET} does not match.
#
# It prints only the file, the line number and the rule name. It never prints the matched text, so a real secret
# is not copied into the CI log. If it fails: remove the value, rotate the credential if it was real, and read it
# from an environment variable instead.
#
# Usage: .github/scripts/secret-scan.sh            (scans `git ls-files` of this repository)
#        .github/scripts/secret-scan.sh FILE...    (scans only the given files)
set -euo pipefail

SELF_PATH=".github/scripts/secret-scan.sh"
BATCH_SIZE=200
FORBIDDEN_NAME_PATTERN='(^|/)\.env(\.[A-Za-z0-9_-]+)*$|(^|/)[A-Za-z0-9_-]*\.env$|\.(pem|key|p12|pfx|jks|keystore)$|(^|/)application-prod(uction)?\.|(^|/)(id_rsa|id_ed25519)|service-account[^/]*\.json$|(^|/)(\.npmrc|\.netrc|\.pypirc)$'
ALLOWED_ENV_FILE_PATTERN='(^|/)\.env\.example$'
CONFIG_FILE_PATTERN='\.(properties|ya?ml|json|xml|toml|conf|ini)$|(^|/)(docker-compose[^/]*|Dockerfile[^/]*)$'
CONFIG_LITERAL_PATTERN='(password|passwd|secret|token|api[_-]?key|private[_-]?key)[A-Za-z0-9_.-]*["'"'"']?[[:space:]]*[=:][[:space:]]*["'"'"']?[A-Za-z0-9/+_.!@#%^&*~-]{12,}'

# Well-known secret formats: "rule name|extended regular expression".
TOKEN_RULES=(
  "private key block|-----BEGIN [A-Z ]*PRIVATE KEY-----"
  "AWS access key id|AKIA[0-9A-Z]{16}"
  "GitHub token|gh[pousr]_[A-Za-z0-9]{36,}"
  "GitHub fine-grained token|github_pat_[A-Za-z0-9_]{50,}"
  "Slack token|xox[abprs]-[A-Za-z0-9-]{10,}"
  "Google API key|AIza[0-9A-Za-z_-]{35}"
  "signed JWT|eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}"
)

finding_count=0
eligible_files=()
config_files=()

# Records one finding. Prints the file, the line (when known) and the rule, never the matched text.
report_finding() {
  local finding_file="$1" finding_line="$2" finding_rule="$3"
  if [ -n "$finding_line" ]; then
    echo "SECRET-SCAN: ${finding_file}:${finding_line} ${finding_rule}"
  else
    echo "SECRET-SCAN: ${finding_file} ${finding_rule}"
  fi
  finding_count=$((finding_count + 1))
}

# Searches a list of files for one pattern, a batch at a time (one grep process per batch, not per file), and
# reports each matching "file:line" without the line text. Arguments: rule name, pattern, case flag ("" or "i"),
# then the files.
scan_files_for_pattern() {
  local rule_name="$1" pattern="$2" case_flag="$3"
  shift 3
  local -a files_to_scan=("$@")
  local batch_start=0 matching_location
  while [ "$batch_start" -lt "${#files_to_scan[@]}" ]; do
    while IFS= read -r matching_location; do
      [ -n "$matching_location" ] && report_finding "${matching_location%:*}" "${matching_location##*:}" "$rule_name"
    done < <(grep -HInE${case_flag} -e "$pattern" -- "${files_to_scan[@]:batch_start:BATCH_SIZE}" | cut -d: -f1,2 || true)
    batch_start=$((batch_start + BATCH_SIZE))
  done
}

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

if [ "$#" -gt 0 ]; then
  candidate_files=("$@")
else
  mapfile -t candidate_files < <(git ls-files)
fi

for candidate_file in "${candidate_files[@]}"; do
  [ "$candidate_file" = "$SELF_PATH" ] && continue
  [ -f "$candidate_file" ] || continue
  eligible_files+=("$candidate_file")
  if [[ "$candidate_file" =~ $FORBIDDEN_NAME_PATTERN ]] && ! [[ "$candidate_file" =~ $ALLOWED_ENV_FILE_PATTERN ]]; then
    report_finding "$candidate_file" "" "file name must not be tracked"
  fi
  if [[ "$candidate_file" =~ $CONFIG_FILE_PATTERN ]]; then
    config_files+=("$candidate_file")
  fi
done

if [ "${#eligible_files[@]}" -gt 0 ]; then
  for token_rule in "${TOKEN_RULES[@]}"; do
    scan_files_for_pattern "${token_rule%%|*}" "${token_rule#*|}" "" "${eligible_files[@]}"
  done
fi
if [ "${#config_files[@]}" -gt 0 ]; then
  scan_files_for_pattern "credential-like name with a literal value in a config file" \
    "$CONFIG_LITERAL_PATTERN" "i" "${config_files[@]}"
fi

if [ "$finding_count" -gt 0 ]; then
  echo "Secret scan FAILED: ${finding_count} finding(s) in ${#eligible_files[@]} file(s). Values are not printed."
  echo "Remove the value, rotate the credential if it was real, and read it from an environment variable."
  exit 1
fi
echo "Secret scan passed: ${#eligible_files[@]} file(s) checked, no findings."
