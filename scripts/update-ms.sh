#!/usr/bin/env bash

docker compose stop meilisearch
docker compose wait meilisearch

cd ~/meilisearch-data
sudo rm -rf data.ms-old
sudo mv data.ms data.ms-old

docker compose start
