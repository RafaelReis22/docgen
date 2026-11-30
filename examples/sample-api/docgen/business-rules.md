# Business rules

Rules the team wants DocGen to take into account when writing the documentation.

- Orders above 50,000 require manual approval by the finance team before shipping.
- Only active customers can place orders.
- An order can be cancelled until it is shipped.
- Clients must send an `Idempotency-Key` header when creating orders; retries with the same key return the original order.
