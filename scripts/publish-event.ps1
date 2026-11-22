<#
 Publie un message sur l'exchange smartops.events via l'API HTTP de RabbitMQ (pour les expériences de pannes).
 Exemples :
   .\scripts\publish-event.ps1 -RoutingKey ticket.created -Payload '{"eventId":"11111111-1111-1111-1111-111111111111","eventType":"TicketCreated","version":1,"occurredAt":"2026-11-21T10:00:00Z","correlationId":"test-corr-0001","producer":"manual","data":{"ticketId":999,"reference":"TCK-TEST-000999","title":"Test manuel","category":"NETWORK","priority":"LOW","createdBy":1,"createdByEmail":"admin@smartops.local"}}'
   .\scripts\publish-event.ps1 -RoutingKey ticket.created -Payload 'ceci n est pas du JSON'      # message empoisonné -> DLQ
#>
param(
    [Parameter(Mandatory = $true)][string]$RoutingKey,
    [Parameter(Mandatory = $true)][string]$Payload,
    [string]$User = "smartops",
    [string]$Password = $env:RABBITMQ_PASSWORD,
    [string]$Url = "http://localhost:15672"
)
if (-not $Password) { throw "Définir `$env:RABBITMQ_PASSWORD ou passer -Password" }
$token = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${User}:${Password}"))
$body = @{
    properties       = @{ delivery_mode = 2; content_type = "application/json" }
    routing_key      = $RoutingKey
    payload          = $Payload
    payload_encoding = "string"
} | ConvertTo-Json -Depth 5
$result = Invoke-RestMethod -Method Post -Uri "$Url/api/exchanges/%2F/smartops.events/publish" `
    -Headers @{ Authorization = "Basic $token" } -ContentType "application/json" -Body $body
if ($result.routed) { Write-Host "Message publié et routé vers au moins une queue." -ForegroundColor Green }
else { Write-Host "Message publié mais NON routé (aucune queue liée à cette clé)." -ForegroundColor Yellow }
