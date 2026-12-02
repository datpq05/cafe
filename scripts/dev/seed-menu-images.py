#!/usr/bin/env python3
"""Tải ảnh mẫu cho thực đơn (Pexels, giấy phép Pexels: dùng miễn phí) lên Cloudinary.

- Mỗi món có public_id cố định `<CLOUDINARY_FOLDER>/products/<sku>` nên chạy lại không tạo ảnh trùng (ghi đè).
- Cloudinary tự tải ảnh từ Pexels (bản rộng 1600px), máy chạy script không cần tải ảnh về.
- In ra URL HTTPS để đưa vào database/seed/seed.sql; thêm --apply để cập nhật luôn database dev (container cafe-db),
  chỉ những món chưa có ảnh Cloudinary (không ghi đè ảnh quản lý đã tự tải).

Nguồn từng ảnh: docs/menu-images.md. Cách dùng (thư mục gốc repo, cần CLOUDINARY_URL trong .env):
    python3 scripts/dev/seed-menu-images.py            # chỉ tải lên và in URL
    python3 scripts/dev/seed-menu-images.py --apply    # tải lên và cập nhật database dev
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

# SKU -> mã ảnh Pexels (https://www.pexels.com/photo/<id>/)
PRODUCT_PHOTOS = {
    'CF01': 9035556,   # Cà phê sữa đá
    'CF02': 10738363,  # Bạc xỉu
    'CF03': 11137171,  # Artisan Latte
    'CF04': 17541113,  # Caramel Macchiato
    'CF05': 26626461,  # Espresso Tonic
    'TR01': 17525264,  # Trà đào cam sả
    'TR02': 16820484,  # Trà vải
    'TR03': 32599371,  # Matcha latte đá
    'TS01': 13377433,  # Trà sữa oolong
    'TS02': 6412832,   # Trà sữa đường đen
    'TS03': 6412836,   # Trà sữa lài
    'DX01': 3727250,   # Cookie đá xay
    'DX02': 3186751,   # Matcha đá xay
    'NE01': 5511227,   # Nước cam
    'NE02': 11009208,  # Nước dưa hấu
    'BA01': 16402082,  # Bánh su matcha
    'BA02': 30427445,  # Croissant hạnh nhân
    'BA03': 20586637,  # Tiramisu
    'BM01': 5419207,   # Bánh mì phô mai
    'BM02': 1600714,   # Sandwich gà
    'SC01': 12042271,  # Sữa chua đá
    'SC02': 7937483,   # Sữa chua trái cây
}

# Ảnh đại diện danh mục dùng lại ảnh một món tiêu biểu (không tải thêm)
CATEGORY_COVER = {
    'Cà phê': 'CF03', 'Trà': 'TR01', 'Trà sữa': 'TS01', 'Đá xay': 'DX02',
    'Nước ép': 'NE01', 'Bánh ngọt': 'BA03', 'Bánh mặn': 'BM01', 'Sữa chua': 'SC02',
}


def load_env() -> dict:
    env = {}
    for line in (ROOT / '.env').read_text(encoding='utf-8').splitlines():
        if '=' in line and not line.lstrip().startswith('#'):
            key, value = line.split('=', 1)
            env[key.strip()] = value.strip()
    return env


def upload(cloud: str, key: str, secret: str, public_id: str, source_url: str) -> str:
    params = {'public_id': public_id, 'overwrite': 'true', 'timestamp': str(int(time.time()))}
    to_sign = '&'.join(f'{k}={params[k]}' for k in sorted(params)) + secret
    data = {**params, 'file': source_url, 'api_key': key,
            'signature': hashlib.sha1(to_sign.encode()).hexdigest()}
    request = urllib.request.Request(f'https://api.cloudinary.com/v1_1/{cloud}/image/upload',
                                     data=urllib.parse.urlencode(data).encode())
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)['secure_url']


def psql(env: dict, sql: str) -> str:
    return subprocess.run(['docker', 'exec', '-i', 'cafe-db', 'psql', '-v', 'ON_ERROR_STOP=1', '-U',
                           env.get('CAFE_DB_USER', 'cafe'), '-d', env.get('CAFE_DB_NAME', 'cafe_be'), '-At'],
                          input=sql, capture_output=True, text=True, check=True).stdout


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument('--apply', action='store_true', help='Cập nhật image_url trong database dev')
    args = parser.parse_args()

    env = load_env()
    match = re.fullmatch(r'cloudinary://([^:]+):([^@]+)@(.+)', env.get('CLOUDINARY_URL', ''))
    if not match:
        sys.exit('Thiếu CLOUDINARY_URL hợp lệ trong .env')
    key, secret, cloud = match.groups()
    folder = env.get('CLOUDINARY_FOLDER') or 'artisan-cafe'

    urls = {}
    for sku, photo in PRODUCT_PHOTOS.items():
        source = f'https://images.pexels.com/photos/{photo}/pexels-photo-{photo}.jpeg?auto=compress&cs=tinysrgb&w=1600'
        urls[sku] = upload(cloud, key, secret, f'{folder}/products/{sku.lower()}', source)
        print(f'{sku} {urls[sku]}')

    if args.apply:
        lines = []
        for sku, url in urls.items():
            # Không ghi đè ảnh Cloudinary mà quản lý đã tự tải cho món
            lines.append(f"UPDATE products SET image_url = '{url}' WHERE sku = '{sku}' "
                         f"AND (image_url IS NULL OR image_url NOT LIKE 'https://res.cloudinary.com/%' "
                         f"OR image_url LIKE '%/{folder}/products/{sku.lower()}.%');")
        for name, sku in CATEGORY_COVER.items():
            lines.append(f"UPDATE categories SET image_url = '{urls[sku]}' WHERE name = '{name}' AND image_url IS NULL;")
        psql(env, 'BEGIN;\n' + '\n'.join(lines) + '\nCOMMIT;\n')
        print('Đã cập nhật database dev.')


if __name__ == '__main__':
    main()
