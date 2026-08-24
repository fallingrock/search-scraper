#!/usr/bin/env bash

cd $(dirname $0)

if [ ! -e .env ];then
  echo ".env file not found"
  exit 128
fi

source .env

cd $LOCAL_DIR
ssh $REMOTE_USER "rm -f $REMOTE_DIR/$FILENAME"
scp -o Compression=no $FILENAME $REMOTE_USER:$REMOTE_DIR/$FILENAME

if [ $? -eq 0 ];then
  MESSAGE="Meilisearch snapshot copy complete"
  SOUND="magic"
else
  MESSAGE="Meilisearch snapshot copy FAILED"
  SOUND="cosmic"
fi

curl --silent \
  --output /dev/null \
  --form-string "token=$PO_APP_TOKEN" \
  --form-string "user=$PO_USER_KEY" \
  --form-string "message=$MESSAGE" \
  --form-string "sound=$SOUND" \
  https://api.pushover.net/1/messages.json

