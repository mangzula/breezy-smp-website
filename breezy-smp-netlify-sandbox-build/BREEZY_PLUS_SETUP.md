# Breezy+ recurring subscription setup

The application code is sandbox-only. Do not enable live PayPal billing until the complete sandbox purchase, renewal, cancellation, server entitlement, and expiry flow has been tested. Payment-account setup and any eventual live-payment approval must be handled by the responsible adult account holder.

## 1. Apply the D1 migration

Apply `migrations/0005_breezy_subscriptions.sql` to the existing database bound to `BREEZY_LINK_DB`. Do not create a separate database; the subscription endpoints use the same BreezyLink account database.

## 2. Create three monthly PayPal Sandbox plans

In the PayPal Sandbox account, create one product and three monthly recurring plans with these exact USD amounts:

| Plan | Monthly price | Home slots |
| --- | ---: | ---: |
| Breezy+ | $2.49 | +9 |
| Breezy++ | $4.99 | +27 |
| Breezy+++ | $8.49 | +90 |

Copy each generated PayPal plan ID into the matching Cloudflare Pages environment variable:

- `PAYPAL_PLAN_BREEZY_PLUS`
- `PAYPAL_PLAN_BREEZY_PLUS_PLUS`
- `PAYPAL_PLAN_BREEZY_PLUS_PLUS_PLUS`

The PayPal plan's billing cycle and amount must match the table. The application does not create or change PayPal billing plans automatically.

## 3. Configure the subscription webhook

Create a PayPal Sandbox webhook for:

`https://breezy-smp.pages.dev/api/paypal/subscriptions-webhook`

Subscribe it to these event types:

- `BILLING.SUBSCRIPTION.ACTIVATED`
- `BILLING.SUBSCRIPTION.UPDATED`
- `BILLING.SUBSCRIPTION.CANCELLED`
- `BILLING.SUBSCRIPTION.EXPIRED`
- `BILLING.SUBSCRIPTION.SUSPENDED`
- `BILLING.SUBSCRIPTION.PAYMENT.FAILED`
- `PAYMENT.SALE.COMPLETED`

Set its webhook ID as the Cloudflare Pages secret `PAYPAL_SUBSCRIPTIONS_WEBHOOK_ID`. Keep the existing one-time store webhook and its `PAYPAL_WEBHOOK_ID` unchanged.

## 4. Confirm existing bindings and server token

The Pages project must already have its `BREEZY_LINK_DB` D1 binding, PayPal Sandbox `PAYPAL_CLIENT_ID` and `PAYPAL_CLIENT_SECRET`, and the existing server delivery token. The server's `website.store-token` in BreezyCore's config must match the Cloudflare server token exactly.

The subscription sync endpoint accepts the existing `BREEZY_STORE_DELIVERY_TOKEN` (and the legacy `BREEZY_STORE_TOKEN`) secret.

## 5. Sandbox test checklist

- Link a Minecraft account with BreezyLink.
- Start each plan from the Player Hub and approve it with a PayPal Sandbox buyer.
- Confirm the signed webhook changes the subscription to ACTIVE.
- Confirm the server receives the matching +9, +27, or +90 home entitlement and TAB shows the correct Breezy+ tier separately from the permanent rank.
- Confirm renewal updates the paid-through date.
- Cancel renewal and confirm access remains until the recorded paid-through date.
- Confirm expired subscription-only home slots are removed while permanent base, rank, and Mangcoin-purchased slots remain.
- Confirm a second active tier cannot overlap the first.

The subscription create endpoint intentionally rejects non-Sandbox PayPal environments. Live recurring billing remains disabled in code.
