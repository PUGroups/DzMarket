#!/usr/bin/env sh
# الاستعمال:  ./push-to-github.sh https://github.com/<user>/DzMarket.git
# سيطلب GitHub اسم المستخدم وكلمة المرور = Personal Access Token (صلاحية repo)، أو استعمل رابط SSH.
set -e
REMOTE="${1:?usage: ./push-to-github.sh <repo-url>}"
git init -q -b main 2>/dev/null || git init -q
git symbolic-ref HEAD refs/heads/main
git add -A
git -c user.name="${GIT_NAME:-DzMarket}" -c user.email="${GIT_EMAIL:-dzmarket@users.noreply.github.com}" \
    commit -q -m "DzMarket: phases 1-3 + hidden WebView renderer" || true
git remote remove origin 2>/dev/null || true
git remote add origin "$REMOTE"
git push -u origin main
