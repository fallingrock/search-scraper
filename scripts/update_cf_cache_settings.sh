#!/usr/bin/env bash

cd $(dirname $0)

if [ ! -e .env ];then
  echo ".env file not found"
  exit 128
fi

. .env

JSON_PAYLOAD=$(jq -n --arg month "$(date +%Y%m)" \
'{
    expression: ("(http.request.full_uri wildcard r"\https://archive.midrange.com/*/" + $month + "/*\")"),
    description: "Disable caching for current month archives",
    action: "set_cache_settings",
    action_parameters: {
       cache: false
    }
 }
')

curl "https://api.cloudflare.com/client/v4/zones/$ZONE_ID/rulesets/$RULESET_ID/rules/$RULE_ID" \
	--request PATCH \
	--header "Authorization: Bearer $CLOUDFLARE_API_TOKEN" \
	--header "Content-Type: application/json" \
	--header "Accept: application/json" \
	--data "$JSON_PAYLOAD" \
	--output /tmp/cf_cache_update.log \
	--silent


