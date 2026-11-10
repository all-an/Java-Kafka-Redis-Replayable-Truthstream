import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Subscription, timer } from 'rxjs';
import {
  EventLogEntry,
  OrderStatus,
  OrderView
} from './models/order.model';
import { TruthstreamApiService } from './services/truthstream-api.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css'
})
export class AppComponent implements OnInit, OnDestroy {
  private static readonly POLL_INTERVAL_MS = 1000;
  private static readonly MAX_EVENT_LOG_SIZE = 40;

  customerId = '';
  amount: number | null = 49.99;

  orders: OrderView[] = [];
  eventLog: EventLogEntry[] = [];
  isSubmitting = false;
  isRebuilding = false;
  pollingActive = true;
  errorBanner: string | null = null;

  private readonly knownOrderStatuses = new Map<string, OrderStatus>();
  private pollSubscription?: Subscription;

  constructor(private readonly apiService: TruthstreamApiService) {}

  ngOnInit(): void {
    this.startPolling();
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  startPolling(): void {
    this.stopPolling();
    this.pollingActive = true;
    this.pollSubscription = timer(0, AppComponent.POLL_INTERVAL_MS).subscribe(() => {
      this.refreshOrders();
    });
  }

  stopPolling(): void {
    this.pollingActive = false;
    this.pollSubscription?.unsubscribe();
  }

  refreshOrders(): void {
    this.apiService.listOrders().subscribe({
      next: (fetchedOrders) => {
        this.errorBanner = null;
        this.detectStatusTransitions(fetchedOrders);
        this.orders = fetchedOrders;
      },
      error: () => {
        this.errorBanner =
          'Unable to reach order-view-service on :8083. Ensure Docker and Spring Boot services are running.';
      }
    });
  }

  submitOrder(): void {
    const trimmedCustomer = this.customerId.trim();
    if (!trimmedCustomer || !this.amount || this.amount <= 0) {
      return;
    }

    this.isSubmitting = true;
    this.apiService
      .createOrder({ customerId: trimmedCustomer, amount: this.amount })
      .subscribe({
        next: (created) => {
          this.isSubmitting = false;
          this.customerId = '';
          this.knownOrderStatuses.set(created.id, 'CREATED');
          this.appendLog(
            'CREATED',
            `POST /orders committed order + outbox entry for ${created.customerId} ($${created.amount.toFixed(2)})`,
            created.id
          );
          this.refreshOrders();
        },
        error: () => {
          this.isSubmitting = false;
          this.appendLog('ERROR', 'Failed to create order via order-service (:8081)');
        }
      });
  }

  triggerCacheRebuild(): void {
    this.isRebuilding = true;
    this.orders = [];
    this.knownOrderStatuses.clear();

    this.apiService.rebuildCache().subscribe({
      next: (summary) => {
        this.isRebuilding = false;
        this.appendLog(
          'REBUILD',
          `Flushed ${summary.keysFlushed} Redis key(s); replaying [${summary.replayedTopics.join(', ')}] from offset 0`
        );
        this.refreshOrders();
      },
      error: () => {
        this.isRebuilding = false;
        this.appendLog('ERROR', 'Failed to trigger cache rebuild on order-view-service (:8083)');
      }
    });
  }

  countByStatus(status: OrderStatus): number {
    return this.orders.filter((order) => order.status === status).length;
  }

  private detectStatusTransitions(fetchedOrders: OrderView[]): void {
    for (const order of fetchedOrders) {
      const previous = this.knownOrderStatuses.get(order.id);
      if (!previous) {
        this.knownOrderStatuses.set(order.id, order.status);
        this.appendLog(
          order.status,
          `Materialized in Redis view with status ${order.status}`,
          order.id
        );
      } else if (previous !== order.status) {
        this.knownOrderStatuses.set(order.id, order.status);
        this.appendLog(
          order.status,
          `State transition ${previous} -> ${order.status}`,
          order.id
        );
      }
    }
  }

  private appendLog(
    badge: EventLogEntry['badge'],
    message: string,
    orderId?: string
  ): void {
    const entry: EventLogEntry = {
      timestamp: new Date().toISOString().substring(11, 23),
      orderId,
      message,
      badge
    };
    this.eventLog = [entry, ...this.eventLog].slice(0, AppComponent.MAX_EVENT_LOG_SIZE);
  }
}
