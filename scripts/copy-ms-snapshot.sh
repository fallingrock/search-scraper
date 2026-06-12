#!/usr/bin/env bash

filename="data.ms.snapshot"
remoteFile="meilisearch-data/snapshots/$filename"
remoteUser="ubuntu@search.midrange.com"

cd ~/meilisearch-data/snapshots
ssh $remoteUser "chmod u+w $remoteFile"
scp -o Compression=no $filename $remoteUser:$remoteFile
