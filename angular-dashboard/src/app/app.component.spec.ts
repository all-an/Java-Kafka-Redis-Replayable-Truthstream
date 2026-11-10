import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AppComponent } from './app.component';
import { TruthstreamApiService } from './services/truthstream-api.service';

describe('AppComponent', () => {
  let apiServiceSpy: jasmine.SpyObj<TruthstreamApiService>;

  beforeEach(async () => {
    apiServiceSpy = jasmine.createSpyObj<TruthstreamApiService>('TruthstreamApiService', [
      'createOrder',
      'listOrders',
      'getOrder',
      'rebuildCache'
    ]);
    apiServiceSpy.listOrders.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [{ provide: TruthstreamApiService, useValue: apiServiceSpy }]
    }).compileComponents();
  });

  it('detects status transitions from PAYMENT_PENDING to PAID and records event log entries', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    component.stopPolling();

    apiServiceSpy.listOrders.and.returnValue(
      of([
        {
          id: 'order-12345678',
          customerId: 'customer-1',
          amount: 40,
          status: 'PAYMENT_PENDING',
          updatedAt: '2026-01-01T00:00:00Z'
        }
      ])
    );
    component.refreshOrders();
    expect(component.orders.length).toBe(1);
    expect(component.countByStatus('PAYMENT_PENDING')).toBe(1);

    apiServiceSpy.listOrders.and.returnValue(
      of([
        {
          id: 'order-12345678',
          customerId: 'customer-1',
          amount: 40,
          status: 'PAID',
          updatedAt: '2026-01-01T00:00:02Z'
        }
      ])
    );
    component.refreshOrders();
    expect(component.countByStatus('PAID')).toBe(1);
    expect(component.eventLog[0].message).toContain('PAYMENT_PENDING -> PAID');
  });

  it('submits a new order and resets the customerId input', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    component.stopPolling();

    apiServiceSpy.createOrder.and.returnValue(
      of({
        id: 'order-99999999',
        customerId: 'alice',
        amount: 99.5,
        status: 'CREATED',
        createdAt: '2026-01-01T00:00:00Z'
      })
    );

    component.customerId = 'alice';
    component.amount = 99.5;
    component.submitOrder();

    expect(apiServiceSpy.createOrder).toHaveBeenCalledWith({
      customerId: 'alice',
      amount: 99.5
    });
    expect(component.customerId).toBe('');
    expect(component.eventLog[0].badge).toBe('CREATED');
  });

  it('flushes local state and triggers rebuildCache on order-view-service', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    component.stopPolling();

    apiServiceSpy.rebuildCache.and.returnValue(
      of({
        keysFlushed: 5,
        replayedTopics: ['orders.created', 'payments.processed'],
        triggeredAt: '2026-01-01T00:00:10Z'
      })
    );

    component.triggerCacheRebuild();

    expect(apiServiceSpy.rebuildCache).toHaveBeenCalled();
    expect(component.eventLog[0].badge).toBe('REBUILD');
    expect(component.eventLog[0].message).toContain('Flushed 5 Redis key(s)');
  });
});
