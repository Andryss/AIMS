# Загрузка 50 видов и 150 фотографий

Из этой папки скопируйте [архив](aims-alien-catalog.tar.gz) и подключитесь к стенду.

```sh
scp -P PORT aims-alien-catalog.tar.gz USER@HOST:./
ssh -p PORT USER@HOST
```

На стенде от имени пользователя бэкенда укажите адрес БД, схему и существующую папку хранилища.

```sh
tar -xzf aims-alien-catalog.tar.gz
sh aims-alien-catalog/import.sh postgresql://DB_USER@DB_HOST:DB_PORT/DB_NAME SCHEMA /path/to/storage
```

На стенде нужны стандартные утилиты и `psql`. Старый дамп очищать не нужно.
