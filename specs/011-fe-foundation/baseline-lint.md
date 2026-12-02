# Baseline Lint & Build (`cafe-fe`)

- **Branch**: `011-fe-foundation`
- **Date**: 2026-12-01
- **Status before edits**: Chạy trên mã hiện tại sau `npm ci`, trước khi cài thư viện mới hoặc sửa bất kỳ file nào.

## `npm run lint` (`eslint .`)

- **Exit code**: `1`
- **Summary**: `6 problems (6 errors, 0 warnings)`

```text
/home/hocnguyen/Documents/Projects/Personal Projects/cafe-011-fe/cafe-fe/src/components/ProductDetailModal.tsx
  27:43  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
  28:45  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
  31:41  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
  34:51  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
  35:35  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
  36:29  error  React Hook "useState" is called conditionally. React Hooks must be called in the exact same order in every component render. Did you accidentally call a React Hook after an early return?  react-hooks/rules-of-hooks
```

## `npm run build` (`tsc -b && vite build`)

- **Exit code**: `0`
- **Output**:
  - `1815 modules transformed.`
  - `dist/index.html 0.45 kB`
  - `dist/assets/index-VF0ahpcj.css 34.09 kB`
  - `dist/assets/index-jaMH3A_E.js 230.01 kB`
  - `built in 281ms`
