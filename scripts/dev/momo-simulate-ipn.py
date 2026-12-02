#!/usr/bin/env python3
"""Giả lập MoMo gửi IPN "thanh toán thành công" cho một đơn — CHỈ dùng ở máy dev.

MoMo sandbox chỉ trả tiền được bằng app MoMo bản test, và không gọi IPN tới localhost.
Script này thay bước đó: tìm giao dịch MoMo đang chờ của đơn, ký IPN bằng khóa trong .env
(giống MoMo ký) rồi gửi tới backend local. Backend vẫn kiểm chữ ký, partnerCode, mã giao dịch
và số tiền như với IPN thật.

Cách dùng (từ thư mục gốc repo):
    python3 scripts/dev/momo-simulate-ipn.py A1026            # thanh toán thành công
    python3 scripts/dev/momo-simulate-ipn.py A1026 --fail      # MoMo báo thất bại
"""
import argparse
import hashlib
import hmac
import json
import random
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FIELDS = ['amount', 'extraData', 'message', 'orderId', 'orderInfo', 'orderType', 'partnerCode',
          'payType', 'requestId', 'responseTime', 'resultCode', 'transId']


def load_env() -> dict:
    env = {}
    for line in (ROOT / '.env').read_text(encoding='utf-8').splitlines():
        if '=' in line and not line.lstrip().startswith('#'):
            key, value = line.split('=', 1)
            env[key.strip()] = value.strip()
    return env


def pending_payment(env: dict, order_code: str):
    if not order_code.replace('-', '').isalnum():
        sys.exit('Mã đơn không hợp lệ')
    sql = ("select p.provider_txn_ref, p.amount, o.guest_token from payments p "
           "join orders o on o.id = p.order_id "
           f"where p.provider = 'MOMO' and p.status = 'PENDING' and o.code = '{order_code}' "
           "order by p.id desc limit 1")
    out = subprocess.run(['docker', 'exec', 'cafe-db', 'psql', '-U', env.get('CAFE_DB_USER', 'cafe'),
                          '-d', 'cafe_be', '-Atc', sql], capture_output=True, text=True, check=True).stdout.strip()
    if not out:
        sys.exit(f'Đơn {order_code} không có giao dịch MoMo đang chờ (đã thanh toán, đã hủy hoặc chưa bấm thanh toán MoMo).')
    txn_ref, amount, guest_token = out.split('|')
    return txn_ref, int(amount), guest_token


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('order_code', help='Mã đơn, ví dụ A1026')
    parser.add_argument('--fail', action='store_true', help='Giả lập MoMo báo thất bại thay vì thành công')
    parser.add_argument('--backend', default='http://localhost:8080')
    args = parser.parse_args()

    env = load_env()
    access_key, secret_key, partner = env['MOMO_ACCESS_KEY'], env['MOMO_SECRET_KEY'], env['MOMO_PARTNER_CODE']
    if not (access_key and secret_key and partner):
        sys.exit('Thiếu MOMO_PARTNER_CODE / MOMO_ACCESS_KEY / MOMO_SECRET_KEY trong .env')

    txn_ref, amount, guest_token = pending_payment(env, args.order_code)
    now = int(time.time() * 1000)
    params = {
        'amount': str(amount), 'extraData': '',
        'message': 'Giao dịch thất bại.' if args.fail else 'Thành công.',
        'orderId': txn_ref, 'orderInfo': f'Thanh toan don {args.order_code}', 'orderType': 'momo_wallet',
        'partnerCode': partner, 'payType': 'qr', 'requestId': f'dev-sim-{now}', 'responseTime': str(now),
        'resultCode': '1006' if args.fail else '0', 'transId': str(random.randint(10**9, 10**10 - 1)),
    }
    raw = 'accessKey=' + access_key + ''.join(f'&{k}={params[k]}' for k in FIELDS)
    body = {**params, 'amount': amount, 'resultCode': int(params['resultCode']), 'transId': int(params['transId']),
            'responseTime': now, 'signature': hmac.new(secret_key.encode(), raw.encode(), hashlib.sha256).hexdigest()}

    request = urllib.request.Request(f'{args.backend}/api/public/momo/ipn', data=json.dumps(body).encode(),
                                     headers={'Content-Type': 'application/json'})
    try:
        status = urllib.request.urlopen(request, timeout=20).status
    except urllib.error.HTTPError as error:
        status = error.code
    print(f'IPN {"thất bại" if args.fail else "thành công"} cho {args.order_code} ({amount:,}đ) -> HTTP {status}'.replace(',', '.'))
    print(f'Xem đơn: http://localhost:5173/orders/{guest_token}')


if __name__ == '__main__':
    main()
