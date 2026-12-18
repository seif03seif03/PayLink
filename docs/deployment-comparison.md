# Deployment comparison

**Scope and date:** PayLink demonstration stack, 18 December 2026. Costs are
illustrative USD/month, before tax and discounts; cloud figures exclude staff
time. The choices are not equivalent in availability, management or capacity.

| Option | Cost | Scaling | Main risks and operations |
| --- | --- | --- | --- |
| **Team laptop, Docker Compose** | No cloud subscription for the stack. Electricity, network, hardware and administrator time are real but not estimated. | Limited by one laptop; containers can be resized or replicated manually. The database and event bus remain shared bottlenecks. | Power, sleep, disk and network failures interrupt service. The team owns host security, backups, recovery and the self-hosted runner. Local demonstration is already verified. |
| **AWS Lightsail VM, Compose** | Example Linux 4 GB/2 vCPU/80 GB bundle: **$24/month**; snapshots, excess transfer and other services may cost extra. Actual sizing must be measured. | Resize the VM, or add instances and separately redesign networking and database access. A single VM does not automatically provide failover. | The team manages OS patches, Docker, PostgreSQL, secrets, backups and restoration; one VM/disk remains a failure domain. CPU is burst-limited on smaller bundles. |
| **Amazon ECS on AWS Fargate plus RDS PostgreSQL** | Example: one Linux/x86 task containing app and three mocks, 0.5 vCPU and 2 GB, running 730 hours: **about $21.27/month for Fargate compute alone**. RDS compute/storage/backups, load balancer, network, logs, image storage and taxes are additional. | ECS can add task replicas; a separately sized managed database still constrains throughput. The scheduled payment and event workers require concurrency verification when replicated. | More moving parts and variable charges; network, secrets, deployment roles, database availability and backup configuration still need engineering. A single RDS instance is not multi-AZ by default. |

The Fargate calculation is `730 × (0.5 × 3600 × $0.000011244 + 2 × 3600 ×
$0.000001235) = $21.27`, using the AWS US East (N. Virginia) Linux/x86 example
rates. It assumes constant operation, one task and no free-tier credit; it is not
a full-stack quote. The 0.5-vCPU/2-GB task is an untested sizing assumption, and
the one-off seed job is excluded. The VM bundle and its capacity are likewise
illustrative. See [Lightsail bundles](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-bundles.html),
[Lightsail CPU bursting](https://docs.aws.amazon.com/lightsail/latest/userguide/baseline-cpu-performance.html),
[Fargate pricing](https://aws.amazon.com/fargate/pricing/) and
[RDS PostgreSQL pricing](https://aws.amazon.com/rds/postgresql/pricing/).

For the student demo, the existing laptop deployment has the lowest incremental
cash cost and simplest setup. A VM is the closest cloud migration of the current
Compose topology. ECS and RDS reduce host administration and support more flexible
scaling, but require a new deployment design, a database migration plan and a
complete cost estimate before adoption. None of these options establishes the
project's throughput target without measurement.
