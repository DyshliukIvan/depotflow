# Deployment notes

**Local:** run the Compose instructions in the README. Application logs are on standard output. Health is at `/actuator/health`; readiness includes PostgreSQL and liveness does not. Prometheus-format metrics are exposed at `/actuator/prometheus` and require an admin bearer token.

**Kubernetes:** `kubectl kustomize k8s` renders the supplied manifests without deployment. Before applying them to a selected cluster:

1. Build and make the image available to the cluster, then substitute its registry name and immutable tag in the Deployment. The local image name in the manifest is only a placeholder.
2. Provision PostgreSQL and set the DB URL and username in the ConfigMap. Use managed TLS settings as appropriate.
3. Create the namespace, then provision the `depotflow-db` Secret in that namespace with `DB_PASSWORD`, `DEPOTFLOW_SIGNING_KEY` (Base64 of at least 32 random bytes, shared by all replicas), and optionally `DEPOTFLOW_ADMIN_PASSWORD` for first boot. Remove the bootstrap credential from the workload after provisioning the administrator. Never commit the Secret file.
4. Apply the manifests only in the intended Kubernetes context. The Service is internal. Use a port forward for a local demo and TLS ingress for a real environment.

The Kubernetes template deploys core DepotFlow only, without Kafka or Redis. The Compose reporting overlay configures a single local broker without external exposure; it is not a production cluster template. The reporting pipeline delivers at least once, deduplicates by event ID, and uses a five-second cache. Published outbox entries and consumed IDs are retained for the demo, so an operational deployment needs a retention strategy. For a public deployment add rate limiting, backup/restore procedures and operational alerts.
