#requires -Version 7.0
param([string]$BaseUrl = 'http://127.0.0.1:18080', [switch]$Reporting)

$ErrorActionPreference = 'Stop'
if (-not $env:DEPOTFLOW_ADMIN_PASSWORD) {
    throw 'Set DEPOTFLOW_ADMIN_PASSWORD to the password used to bootstrap this instance.'
}

function Call-Api {
    param([string]$Method, [string]$Path, $Body, [int]$Expected = 200, [hashtable]$Headers = @{})
    $args = @{
        Uri = "$BaseUrl$Path"
        Method = $Method
        Headers = $Headers
        SkipHttpErrorCheck = $true
        TimeoutSec = 15
    }
    if ($null -ne $Body) {
        $args.ContentType = 'application/json'
        $args.Body = $Body | ConvertTo-Json -Compress
    }
    $response = Invoke-WebRequest @args
    if ($response.StatusCode -ne $Expected) {
        throw "$Method ${Path}: expected $Expected, got $($response.StatusCode)"
    }
    $json = [Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
    if ($json) { $json | ConvertFrom-Json }
}

function Assert-Equal($Expected, $Actual, $Label) {
    if ($Expected -ne $Actual) { throw "${Label}: expected $Expected, got $Actual" }
}

$tag = [guid]::NewGuid().ToString('N').Substring(0, 12)
$health = Call-Api GET '/actuator/health'
Assert-Equal UP $health.status 'Health'
$dashboard = Invoke-WebRequest -Uri "$BaseUrl/dashboard/" -SkipHttpErrorCheck -TimeoutSec 15
Assert-Equal 200 $dashboard.StatusCode 'Dashboard page'
$asset = [regex]::Match($dashboard.Content, 'src="(/dashboard/assets/[^"]+\.js)"')
if (-not $asset.Success) { throw 'Dashboard JS asset missing in HTML.' }
$javascript = Invoke-WebRequest -Uri "$BaseUrl$($asset.Groups[1].Value)" -SkipHttpErrorCheck -TimeoutSec 15
Assert-Equal 200 $javascript.StatusCode 'Dashboard compiled JS'
Call-Api GET '/api/products' -Expected 401
$credentials = @{username='admin'; password=$env:DEPOTFLOW_ADMIN_PASSWORD}
$login = Call-Api POST '/api/auth/login' $credentials
$renewed = Call-Api POST '/api/auth/refresh' @{refreshToken=$login.refreshToken}
Call-Api POST '/api/auth/refresh' @{refreshToken=$login.refreshToken} -Expected 401 | Out-Null
$admin = @{Authorization="Bearer $($renewed.accessToken)"}
$workerCred = @{username="worker-$tag"; password=[guid]::NewGuid().ToString('N')}
Call-Api POST '/api/users' ($workerCred + @{role='WORKER'}) 201 $admin
$workerToken = Call-Api POST '/api/auth/login' $workerCred
$worker = @{Authorization="Bearer $($workerToken.accessToken)"}
Call-Api POST '/api/products' @{sku="forbidden-$tag";name='Forbidden'} 403 $worker

$product = Call-Api POST '/api/products' @{sku="test-$tag";name='Smoke test product'} 201 $admin
$warehouse = Call-Api POST '/api/warehouses' @{code="test-$tag";name='Smoke test warehouse'} 201 $admin
$item = Call-Api POST '/api/stock-items' @{productId=$product.id;warehouseId=$warehouse.id} 201 $admin
$stock = "/api/stock-items/$($item.id)"
Call-Api POST "$stock/receive" @{quantity=0} 400 $worker | Out-Null
$key = $worker + @{'Idempotency-Key'="receive-$tag"}
Call-Api POST "$stock/receive" @{quantity=2} 200 $key | Out-Null
Call-Api POST "$stock/receive" @{quantity=2} 200 $key | Out-Null
Call-Api POST "$stock/receive" @{quantity=3} 409 $key | Out-Null
$updated = Call-Api GET $stock -Headers $admin
Assert-Equal 2 $updated.onHand 'Repeated receive changes stock once'
$history = Call-Api GET "$stock/movements" -Headers $admin
Assert-Equal 1 @($history.items).Count 'One movement persisted'
Assert-Equal RECEIVE $history.items[0].type 'Receive movement type'

$reserve = @{reference="cancel-$tag"; stockItemId=$item.id; quantity=1}
$order = Call-Api POST '/api/orders' $reserve 201 $admin
$again = Call-Api POST '/api/orders' $reserve 201 $admin
Assert-Equal $order.id $again.id 'Reservation replay'
Call-Api POST "/api/orders/$($order.id)/ship" -Expected 409 -Headers $worker | Out-Null
Call-Api POST "/api/orders/$($order.id)/cancel" -Headers $admin | Out-Null
$cancelled = Call-Api GET $stock -Headers $admin
Assert-Equal 0 $cancelled.reserved 'Cancelled order releases stock'

$ship = Call-Api POST '/api/orders' @{reference="ship-$tag";stockItemId=$item.id;quantity=1} 201 $admin
Call-Api POST "/api/orders/$($ship.id)/pick" -Headers $worker | Out-Null
Call-Api POST "/api/orders/$($ship.id)/ship" -Headers $worker | Out-Null
Call-Api POST "/api/orders/$($ship.id)/ship" -Headers $worker | Out-Null
$shipped = Call-Api GET $stock -Headers $admin
Assert-Equal 1 $shipped.onHand 'Shipping replay subtracts inventory once'

$itemId = $item.id
$results = 1..2 | ForEach-Object -Parallel {
    $body = @{reference="race-$using:tag-$_";stockItemId=$using:itemId;quantity=1} | ConvertTo-Json -Compress
    $result = Invoke-WebRequest -Uri "$using:BaseUrl/api/orders" -Method Post -Headers $using:admin `
        -ContentType 'application/json' -Body $body -SkipHttpErrorCheck -TimeoutSec 15
    [int]$result.StatusCode
}
Assert-Equal '201,409' (($results | Sort-Object) -join ',') 'Concurrent reservation'
$final = Call-Api GET $stock -Headers $admin
Assert-Equal 0 $final.available 'Last item reserved exactly once'
$history = Call-Api GET "$stock/movements?type=RESERVE&size=2" -Headers $admin
Assert-Equal 2 @($history.items).Count 'Filtered movement page size'
Assert-Equal $true $history.hasNext 'Filtered movement pagination'
if ($Reporting) {
    $path = "/api/reports/stock-items/$itemId/movement-totals"
    $deadline = (Get-Date).AddSeconds(35)
    do {
        $report = Call-Api GET $path -Headers $admin
        $totals = @{}
        foreach ($entry in $report.totals) { $totals[$entry.type] = $entry.quantity }
        if ($totals.RECEIVE -eq 2 -and $totals.RESERVE -eq 3 -and $totals.RELEASE -eq 1 -and $totals.SHIP -eq 1) { break }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    Assert-Equal 2 $totals.RECEIVE 'Kafka received total'
    Assert-Equal 3 $totals.RESERVE 'Kafka reserved total'
    Assert-Equal 1 $totals.RELEASE 'Kafka released total'
    Assert-Equal 1 $totals.SHIP 'Kafka shipped total'
}
Call-Api POST '/api/auth/logout' @{refreshToken=$renewed.refreshToken} 204
Call-Api POST '/api/auth/refresh' @{refreshToken=$renewed.refreshToken} 401 | Out-Null
'Smoke test passed: auth, permissions, validation, persisted history, idempotency, fulfillment and concurrent reservation.'
if ($Reporting) { 'Reporting test passed: movement totals from the async pipeline.' }
