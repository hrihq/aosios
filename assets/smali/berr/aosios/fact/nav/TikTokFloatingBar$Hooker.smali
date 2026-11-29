.class public final Lberr/aosios/fact/nav/TikTokFloatingBar$Hooker;
.super Ljava/lang/Object;


# interfaces
.implements Lio/github/libxposed/api/XposedInterface$Hooker;


# instance fields
.field final synthetic this$0:Lberr/aosios/fact/nav/TikTokFloatingBar;


# direct methods
.method public constructor <init>(Lberr/aosios/fact/nav/TikTokFloatingBar;)V
    .locals 0

    iput-object p1, p0, Lberr/aosios/fact/nav/TikTokFloatingBar$Hooker;->this$0:Lberr/aosios/fact/nav/TikTokFloatingBar;

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public intercept(Lio/github/libxposed/api/XposedInterface$Chain;)Ljava/lang/Object;
    .locals 2

    invoke-interface {p1}, Lio/github/libxposed/api/XposedInterface$Chain;->proceed()Ljava/lang/Object;

    move-result-object v0

    invoke-interface {p1}, Lio/github/libxposed/api/XposedInterface$Chain;->getThisObject()Ljava/lang/Object;

    move-result-object v1

    instance-of p1, v1, Landroid/app/Activity;

    if-nez p1, :cond_0

    return-object v0

    :cond_0
    check-cast v1, Landroid/app/Activity;

    :try_start_0
    invoke-static {v1}, Lberr/aosios/fact/nav/TikTokFloatingBar;->attach(Landroid/app/Activity;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    goto :goto_0

    :catchall_0
    move-exception v1

    :goto_0
    return-object v0
.end method
