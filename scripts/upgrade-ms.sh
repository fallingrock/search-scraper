#!/usr/bin/env bash

docker compose rm --stop --force meilisearch

cd ~/meilisearch-data
sudo rm -rf data.ms-old
sudo mv data.ms data.ms-old

docker compose up --detach
