#!/bin/sh
set -eu

if [ "$#" -ne 3 ]; then
    echo "Usage: sh $0 postgresql://USER@HOST:PORT/DB SCHEMA /path/to/storage" >&2
    exit 1
fi

db=$1
schema=$2
storage=$3
bundle=$(dirname "$0")
command -v psql >/dev/null || { echo "psql not found" >&2; exit 1; }
[ -d "$storage" ] || { echo "Storage directory not found: $storage" >&2; exit 1; }

# Publish complete files only. A retry reuses identical files and never overwrites existing data.
umask 077
tmp=$(mktemp -d "$storage/.alien-import.XXXXXXXX")
trap 'rm -f "$tmp/photo"; rmdir "$tmp"' EXIT
while read -r id size; do
    src="$bundle/photos/$id"
    dst="$storage/$id"
    if [ ! -f "$src" ] || [ "$(wc -c < "$src")" -ne "$size" ]; then
        echo "Invalid photo: $id" >&2
        exit 1
    fi
    if [ ! -e "$dst" ]; then
        cp "$src" "$tmp/photo"
        ln "$tmp/photo" "$dst"
        rm "$tmp/photo"
    elif ! cmp -s "$src" "$dst"; then
        echo "Conflicting file: $dst" >&2
        exit 1
    fi
done < "$bundle/photos.list"

PGOPTIONS="-c search_path=$schema" psql -X -v ON_ERROR_STOP=1 -d "$db" -f "$bundle/import.sql"
