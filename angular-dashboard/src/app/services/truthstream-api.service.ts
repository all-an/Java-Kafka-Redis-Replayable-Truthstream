import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreatedOrderResponse,
  CreateOrderRequest,
  OrderView,
  RebuildCacheResponse
} from '../models/order.model';

@Injectable({
  providedIn: 'root'
})
export class TruthstreamApiService {
  private readonly orderServiceBaseUrl = 'http://localhost:8081';
  private readonly orderViewBaseUrl = 'http://localhost:8083';

  constructor(private readonly http: HttpClient) {}

  createOrder(request: CreateOrderRequest): Observable<CreatedOrderResponse> {
    return this.http.post<CreatedOrderResponse>(`${this.orderServiceBaseUrl}/orders`, request);
  }

  listOrders(): Observable<OrderView[]> {
    return this.http.get<OrderView[]>(`${this.orderViewBaseUrl}/orders`);
  }

  getOrder(orderId: string): Observable<OrderView> {
    return this.http.get<OrderView>(`${this.orderViewBaseUrl}/orders/${orderId}`);
  }

  rebuildCache(): Observable<RebuildCacheResponse> {
    return this.http.post<RebuildCacheResponse>(
      `${this.orderViewBaseUrl}/admin/rebuild-cache`,
      {}
    );
  }
}
