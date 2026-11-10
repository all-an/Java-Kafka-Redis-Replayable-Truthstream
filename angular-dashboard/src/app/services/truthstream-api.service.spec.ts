import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TruthstreamApiService } from './truthstream-api.service';

describe('TruthstreamApiService', () => {
  let service: TruthstreamApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(TruthstreamApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('posts new orders to order-service (:8081/orders)', () => {
    service.createOrder({ customerId: 'customer-1', amount: 25.5 }).subscribe((res) => {
      expect(res.customerId).toBe('customer-1');
      expect(res.status).toBe('CREATED');
    });

    const req = httpMock.expectOne('http://localhost:8081/orders');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ customerId: 'customer-1', amount: 25.5 });
    req.flush({
      id: '11111111-1111-1111-1111-111111111111',
      customerId: 'customer-1',
      amount: 25.5,
      status: 'CREATED',
      createdAt: '2026-01-01T00:00:00Z'
    });
  });

  it('fetches cached orders from order-view-service (:8083/orders)', () => {
    service.listOrders().subscribe((orders) => {
      expect(orders.length).toBe(1);
      expect(orders[0].status).toBe('PAID');
    });

    const req = httpMock.expectOne('http://localhost:8083/orders');
    expect(req.request.method).toBe('GET');
    req.flush([
      {
        id: '11111111-1111-1111-1111-111111111111',
        customerId: 'customer-1',
        amount: 25.5,
        status: 'PAID',
        updatedAt: '2026-01-01T00:00:02Z'
      }
    ]);
  });

  it('triggers cache rebuild via POST :8083/admin/rebuild-cache', () => {
    service.rebuildCache().subscribe((res) => {
      expect(res.keysFlushed).toBe(3);
      expect(res.replayedTopics).toEqual(['orders.created', 'payments.processed']);
    });

    const req = httpMock.expectOne('http://localhost:8083/admin/rebuild-cache');
    expect(req.request.method).toBe('POST');
    req.flush({
      keysFlushed: 3,
      replayedTopics: ['orders.created', 'payments.processed'],
      triggeredAt: '2026-01-01T00:00:05Z'
    });
  });
});
