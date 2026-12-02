# Artisan Cafe – Frontend

React + TypeScript + Vite + Tailwind. Gọi API qua `/api`, realtime qua `/ws`.

## Chạy dev
```
npm ci
npm run dev
```
Biến môi trường (tùy chọn): `VITE_API_URL` (rỗng = cùng origin).

## Dữ liệu mock
`VITE_USE_MOCK=true` chỉ có tác dụng ở chế độ dev (`npm run dev`); bản build production luôn dùng API thật.

## Kiểm tra
```
npm run lint
npm run build
npm test
```

## Docker
Từ thư mục gốc repo:
```
docker compose --env-file database/.env up -d --build --wait
```
FE chạy tại http://127.0.0.1:3000. Nginx phục vụ file tĩnh (SPA fallback về `index.html`) và proxy `/api`, `/ws` tới service `be`. Image không chứa `.env` hay khóa.
