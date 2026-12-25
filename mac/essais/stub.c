#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <pthread.h>
long _dispatch_main_q=42;
void*objc_getClass(const char*n){fprintf(stderr,"[classe %s]\n",n);return (void*)1;}
void*sel_registerName(const char*n){return strdup(n);}
static long pol=0,beh[3]={0,0,128};
long objc_msgSend(long id,const char*s,long a){fprintf(stderr,"[%ld %s %ld]\n",id,s,strchr(s,':')?a:0);
 if(!strcmp(s,"sharedApplication"))return 100; if(!strcmp(s,"activationPolicy"))return pol; if(!strcmp(s,"setActivationPolicy:")){pol=a;return 0;}
 if(!strcmp(s,"windows"))return 200; if(!strcmp(s,"count"))return 3; if(!strcmp(s,"objectAtIndex:"))return 300+a; if(!strcmp(s,"level"))return id==300?0:101; if(!strcmp(s,"collectionBehavior"))return beh[id-300]; if(!strcmp(s,"setCollectionBehavior:"))beh[id-300]=a; return 0;}
struct j{void(*f)(void*);void*c;}; static void*go(void*p){struct j*x=p;x->f(x->c);return 0;}
void dispatch_async_f(void*q,void*c,void(*f)(void*)){fprintf(stderr,"[file %ld]\n",*(long*)q);struct j*x=malloc(sizeof*x);x->f=f;x->c=c;pthread_t t;pthread_create(&t,0,go,x);}
