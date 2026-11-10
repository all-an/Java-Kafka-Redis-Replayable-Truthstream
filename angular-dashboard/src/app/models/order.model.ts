export type OrderStatus = 'CREATED' | 'PAYMENT_PENDING' | 'PAID';

export interface CreateOrderRequest {
  customerId: string;
  amount: number;
}

export interface CreatedOrderResponse {
  id: string;
  customerId: string;
  amount: number;
  status: OrderStatus;
  createdAt: string;
}

export interface OrderView {
  id: string;
  customerId: string;
  amount: number;
  status: OrderStatus;
  updatedAt: string;
}

export interface RebuildCacheResponse {
  keysFlushed: number;
  replayedTopics: string[];
  triggeredAt: string;
}

export interface EventLogEntry {
  timestamp: string;
  orderId?: string;
  message: string;
  badge: OrderStatus | 'REBUILD' | 'ERROR';
}
