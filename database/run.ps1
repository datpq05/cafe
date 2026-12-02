# Cách dùng: .\run.ps1 up | test | psql | down
# Chỉ có MỘT database ứng dụng (CAFE_DB_NAME, mặc định cafe_be), do Flyway quản lý qua docker compose.
#   up   : khởi động db, chạy migration (Flyway) và nạp dữ liệu mẫu nếu còn trống — giống `docker compose up -d --wait`
#   test : chạy kiểm thử SQL trên database tạm cafe_test (tạo mới mỗi lần, không chạm dữ liệu phát triển)
param([ValidateSet('up', 'test', 'psql', 'down')][string]$Task = 'up')
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
Set-Location $PSScriptRoot
$EnvFile = '../.env' # .env dùng chung ở thư mục gốc
if (-not (Test-Path $EnvFile)) { Copy-Item ../.env.example $EnvFile }
$cfg = @{}
Get-Content $EnvFile -Encoding UTF8 | Where-Object { $_ -match '^\s*[A-Z_]+=' } | ForEach-Object { $k, $v = $_ -split '=', 2; $cfg[$k.Trim()] = $v.Trim() }
$user = $cfg['CAFE_DB_USER']; $name = if ($cfg['CAFE_DB_NAME']) { $cfg['CAFE_DB_NAME'] } else { 'cafe_be' }
$Compose = @('-f', '../docker-compose.yml', '--env-file', $EnvFile) # service db nằm ở compose tổng

function Invoke-Psql([string]$Db, [string[]]$PsqlArgs) {
  docker exec -i cafe-db psql -v ON_ERROR_STOP=1 -q -U $user -d $Db @PsqlArgs
  if ($LASTEXITCODE -ne 0) { throw "psql lỗi ($LASTEXITCODE): $PsqlArgs" }
}
function Get-Migrations { Get-ChildItem migrations -Filter 'V*.sql' | Sort-Object { [int]($_.Name -replace '^V(\d+)__.*', '$1') } }
# Chỉ dùng cho database tạm cafe_test. KHÔNG chạy trên database ứng dụng: ở đó Flyway quản lý lịch sử migration.
function Invoke-Migrate([string]$Db) {
  if ($Db -eq $name) { throw "Không tự migrate $name; dùng .\run.ps1 up (Flyway qua docker compose)" }
  Invoke-Psql $Db @('-c', 'CREATE TABLE IF NOT EXISTS schema_migrations (name text PRIMARY KEY, applied_at timestamptz NOT NULL DEFAULT now())')
  foreach ($m in Get-Migrations) {
    $done = docker exec -i cafe-db psql -tA -U $user -d $Db -c "SELECT 1 FROM schema_migrations WHERE name = '$($m.Name)'"
    if ($LASTEXITCODE -ne 0) { throw 'Không đọc được schema_migrations' }
    if ($done -eq '1') { continue }
    Write-Host "  $($m.Name)"
    Invoke-Psql $Db @('--single-transaction', '-f', "/work/migrations/$($m.Name)", '-c', "INSERT INTO schema_migrations (name) VALUES ('$($m.Name)')")
  }
}
function Start-Db {
  docker compose @Compose up -d --wait db
  if ($LASTEXITCODE -ne 0) { throw 'Không khởi động được PostgreSQL. Kiểm tra Docker Desktop.' }
}

switch ($Task) {
  'up' {
    # db, db-init, db-migrate (Flyway), db-seed — đúng như docker compose up
    docker compose @Compose up -d --wait
    if ($LASTEXITCODE -ne 0) { throw 'Không khởi động được database. Kiểm tra Docker Desktop.' }
  }
  'psql' { docker compose @Compose exec db psql -U $user -d $name }
  'down' { docker compose @Compose stop db }
  'test' {
    Start-Db
    $t = 'cafe_test' # database riêng, không chạm dữ liệu phát triển
    Invoke-Psql 'postgres' @('-c', "DROP DATABASE IF EXISTS $t WITH (FORCE)")
    Invoke-Psql 'postgres' @('-c', "CREATE DATABASE $t")
    Invoke-Migrate $t
    Invoke-Psql $t @('--single-transaction', '-f', '/work/seed/seed.sql')
    Invoke-Psql $t @('-f', '/work/tests/00_helpers.sql')
    $files = @(Get-ChildItem tests -Filter '*.sql' | Where-Object { $_.Name -match '^\d{2}_' -and $_.Name -notmatch '^00_' } | Sort-Object Name)
    if ($files.Count -lt 6) { throw "Chỉ thấy $($files.Count) file kiểm thử" }
    foreach ($f in $files) {
      Invoke-Psql $t @('-f', "/work/tests/$($f.Name)")
      Write-Host "  đạt $($f.Name)"
    }
    docker exec -i cafe-db sh /work/tests/concurrency.sh $t
    if ($LASTEXITCODE -ne 0) { throw 'Kiểm thử đồng thời không đạt' }
    Write-Host '  đạt concurrency.sh'
    Write-Host 'Tất cả kiểm thử đạt.'
  }
}
