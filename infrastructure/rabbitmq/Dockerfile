FROM rabbitmq:3.13-management-alpine
# shovel : rejouer les messages d'une DLQ depuis l'interface ; prometheus : métriques (Phase 7)
RUN rabbitmq-plugins enable --offline rabbitmq_shovel rabbitmq_shovel_management rabbitmq_prometheus
